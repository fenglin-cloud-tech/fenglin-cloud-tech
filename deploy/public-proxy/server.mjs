import http from 'node:http';
import https from 'node:https';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { stat } from 'node:fs/promises';
import { createReadStream } from 'node:fs';
import { pipeline } from 'node:stream';

// 同源托管进程：静态资源 dist + /api 反向代理到公网后端域名。
// 运行约束（函数托管契约）：单前台进程、监听 PORT、绑定 0.0.0.0、启动失败非 0 退出。

const root = fileURLToPath(new URL('./public/', import.meta.url));
const port = Number(process.env.PORT || 8000);
const timeoutMs = Number(process.env.API_TIMEOUT_MS || 30000);
// SSE 首字节可能晚于普通接口（模型生成、检索等），沿用网关 300s 的口径，避免 30s 切断已开始的流
const sseTimeoutMs = Number(process.env.SSE_TIMEOUT_MS || 300000);
const forwardedProto = process.env.FORWARDED_PROTO || 'https';
const upstreamRaw = (process.env.API_UPSTREAM || '').trim();

const PROXY_PREFIXES = ['/api', '/openapi', '/.well-known'];

if (!upstreamRaw) {
  console.error('[fatal] API_UPSTREAM is required, e.g. https://api.example.com');
  process.exit(1);
}

let upstream;
try {
  upstream = new URL(upstreamRaw);
} catch {
  console.error('[fatal] API_UPSTREAM is not a valid absolute URL');
  process.exit(1);
}
if (upstream.protocol !== 'http:' && upstream.protocol !== 'https:') {
  console.error('[fatal] API_UPSTREAM must use http or https');
  process.exit(1);
}
const upstreamModule = upstream.protocol === 'https:' ? https : http;
const upstreamPort = upstream.port ? Number(upstream.port) : upstream.protocol === 'https:' ? 443 : 80;
const upstreamBasePath = upstream.pathname.replace(/\/+$/, '');

const mime = {
  '.html': 'text/html; charset=utf-8', '.js': 'text/javascript; charset=utf-8',
  '.mjs': 'text/javascript; charset=utf-8', '.css': 'text/css; charset=utf-8',
  '.json': 'application/json', '.map': 'application/json', '.gltf': 'model/gltf+json',
  '.glb': 'model/gltf-binary', '.bin': 'application/octet-stream', '.wasm': 'application/wasm',
  '.svg': 'image/svg+xml', '.png': 'image/png', '.jpg': 'image/jpeg',
  '.jpeg': 'image/jpeg', '.webp': 'image/webp', '.ico': 'image/x-icon',
  '.woff': 'font/woff', '.woff2': 'font/woff2', '.ttf': 'font/ttf',
  '.txt': 'text/plain; charset=utf-8', '.mp3': 'audio/mpeg', '.ogg': 'audio/ogg',
  '.wav': 'audio/wav', '.mp4': 'video/mp4',
};

const hopByHop = new Set([
  'connection', 'keep-alive', 'proxy-authenticate', 'proxy-authorization',
  'te', 'trailer', 'transfer-encoding', 'upgrade',
]);

function isProxyPath(pathname) {
  return PROXY_PREFIXES.some(prefix => pathname === prefix || pathname.startsWith(`${prefix}/`));
}

// 流式接口：AI 能力接口与云智 Copilot 的 messages:stream。
// 这两个路径必须放宽首字节超时，否则 30s 会切断仍在生成中的 SSE 流。
const SSE_PATH_PATTERNS = [
  /^\/api\/hub\/v1\/(?:admin\/)?ai\//,
  /^\/api\/intelligence\/v1\/copilot\/conversations\/[^/]+\/messages:stream$/,
];

function isSsePath(pathname) {
  return SSE_PATH_PATTERNS.some(pattern => pattern.test(pathname));
}

function sendJson(response, status, payload) {
  response.writeHead(status, {
    'Content-Type': 'application/json; charset=utf-8',
    'Cache-Control': 'no-store',
    'X-Content-Type-Options': 'nosniff',
  }).end(JSON.stringify(payload));
}

function proxy(request, response, pathname) {
  const clientIp = (request.socket.remoteAddress || '').replace(/^::ffff:/, '');
  const headers = {};
  for (const [name, value] of Object.entries(request.headers)) {
    const lower = name.toLowerCase();
    if (hopByHop.has(lower) || lower === 'host') continue;
    headers[name] = value;
  }
  headers['x-forwarded-for'] = headers['x-forwarded-for']
    ? `${headers['x-forwarded-for']}, ${clientIp}` : clientIp;
  headers['x-forwarded-proto'] = request.headers['x-forwarded-proto'] || forwardedProto;
  headers['x-forwarded-host'] = request.headers['x-forwarded-host'] || request.headers.host || '';
  headers['x-real-ip'] = clientIp;
  headers.host = upstream.host;

  const targetPath = `${upstreamBasePath}${request.url}`;
  const upstreamRequest = upstreamModule.request({
    protocol: upstream.protocol,
    hostname: upstream.hostname,
    port: upstreamPort,
    method: request.method,
    path: targetPath,
    headers,
  }, upstreamResponse => {
    const outHeaders = {};
    for (const [name, value] of Object.entries(upstreamResponse.headers)) {
      if (hopByHop.has(name.toLowerCase())) continue;
      outHeaders[name] = value;
    }
    outHeaders['cache-control'] = 'no-store';
    outHeaders['x-content-type-options'] = 'nosniff';
    response.writeHead(upstreamResponse.statusCode || 502, outHeaders);
    pipeline(upstreamResponse, response, () => {});
  });

  const effectiveTimeout = isSsePath(pathname) ? sseTimeoutMs : timeoutMs;
  upstreamRequest.setTimeout(effectiveTimeout, () => {
    upstreamRequest.destroy(Object.assign(new Error('upstream timeout'), { code: 'ETIMEDOUT' }));
  });
  upstreamRequest.on('error', error => {
    console.error(`[proxy] ${request.method} ${request.url} -> ${error.code || error.message}`);
    if (response.headersSent) {
      response.destroy();
      return;
    }
    sendJson(response, error.code === 'ETIMEDOUT' ? 504 : 502, {
      code: error.code === 'ETIMEDOUT' ? 'API_UPSTREAM_TIMEOUT' : 'API_UPSTREAM_UNAVAILABLE',
      message: '上游服务不可用',
    });
  });
  request.on('aborted', () => upstreamRequest.destroy());
  request.pipe(upstreamRequest);
}

async function serveStatic(request, response, pathname) {
  if (!['GET', 'HEAD'].includes(request.method)) {
    response.writeHead(405, { Allow: 'GET, HEAD' }).end();
    return;
  }
  let filename = path.resolve(root, `.${pathname}`);
  if (filename !== path.resolve(root) && !filename.startsWith(root)) {
    response.writeHead(403).end();
    return;
  }
  let info;
  try {
    info = await stat(filename);
  } catch (error) {
    if (!['ENOENT', 'ENOTDIR'].includes(error.code)) throw error;
    info = null;
  }
  if (info && info.isDirectory()) {
    filename = path.join(filename, 'index.html');
    info = await stat(filename).catch(() => null);
  }
  // SPA history 回退：无扩展名的页面路由返回 index.html，静态资源缺失仍 404。
  if ((!info || !info.isFile()) && !path.extname(pathname)
      && String(request.headers.accept || '').includes('text/html')) {
    filename = path.join(root, 'index.html');
    info = await stat(filename).catch(() => null);
  }
  if (!info || !info.isFile()) {
    response.writeHead(404, { 'Cache-Control': 'no-store' }).end();
    return;
  }
  const etag = `"${info.size.toString(16)}-${Math.trunc(info.mtimeMs).toString(16)}"`;
  const isHtml = path.extname(filename).toLowerCase() === '.html';
  const headers = {
    'Content-Type': mime[path.extname(filename).toLowerCase()] || 'application/octet-stream',
    'Cache-Control': isHtml ? 'no-cache' : 'public, max-age=0, must-revalidate',
    'X-Content-Type-Options': 'nosniff',
    'Referrer-Policy': 'same-origin',
    'Accept-Ranges': 'bytes',
    ETag: etag,
    'Last-Modified': info.mtime.toUTCString(),
  };
  if (request.headers['if-none-match'] === etag) {
    response.writeHead(304, headers).end();
    return;
  }
  let start = 0;
  let end = info.size - 1;
  let status = 200;
  const range = request.headers.range;
  if (range && (!request.headers['if-range'] || request.headers['if-range'] === etag)) {
    const match = /^bytes=(\d*)-(\d*)$/.exec(range);
    if (!match || (!match[1] && !match[2])) {
      response.writeHead(416, { 'Content-Range': `bytes */${info.size}` }).end();
      return;
    }
    if (!match[1]) start = Math.max(0, info.size - Number(match[2]));
    else {
      start = Number(match[1]);
      if (match[2]) end = Math.min(end, Number(match[2]));
    }
    if (!Number.isSafeInteger(start) || !Number.isSafeInteger(end) || start > end || end < 0) {
      response.writeHead(416, { 'Content-Range': `bytes */${info.size}` }).end();
      return;
    }
    status = 206;
    headers['Content-Range'] = `bytes ${start}-${end}/${info.size}`;
  }
  headers['Content-Length'] = Math.max(0, end - start + 1);
  response.writeHead(status, headers);
  if (request.method === 'HEAD' || info.size === 0) response.end();
  else pipeline(createReadStream(filename, { start, end }), response, () => {});
}

const server = http.createServer(async (request, response) => {
  let pathname;
  try {
    pathname = decodeURIComponent(request.url.split('?')[0]);
  } catch {
    response.writeHead(400).end();
    return;
  }
  if (pathname === '/__health') {
    sendJson(response, 200, {
      status: 'ok',
      static_root: true,
      api_configured: true,
      api_protocol: upstream.protocol.replace(':', ''),
    });
    return;
  }
  if (pathname.includes('\0') || pathname.includes('\\') || pathname.split('/').some(part => part === '..')) {
    response.writeHead(403).end();
    return;
  }
  if (isProxyPath(pathname)) {
    proxy(request, response, pathname);
    return;
  }
  try {
    await serveStatic(request, response, pathname);
  } catch (error) {
    if (!response.headersSent) response.writeHead(500).end();
    else response.destroy();
  }
});

server.listen(port, '0.0.0.0', () => {
  console.log(`[static+proxy] listening on ${server.address().port}, api upstream ${upstream.origin}${upstreamBasePath}`);
});
