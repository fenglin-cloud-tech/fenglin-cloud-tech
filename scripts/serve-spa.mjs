import http from 'node:http'
import fs from 'node:fs'
import path from 'node:path'

const [, , dirArg, portArg, apiTarget] = process.argv
if (!dirArg || !portArg) {
  console.error('usage: node serve-spa.mjs <dist-dir> <port> [api-target]')
  process.exit(1)
}

const root = path.resolve(dirArg)
const port = Number(portArg)
const target = apiTarget ? new URL(apiTarget) : null

const MIME = {
  '.html': 'text/html; charset=utf-8',
  '.js': 'text/javascript; charset=utf-8',
  '.mjs': 'text/javascript; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.json': 'application/json; charset=utf-8',
  '.svg': 'image/svg+xml',
  '.png': 'image/png',
  '.jpg': 'image/jpeg',
  '.ico': 'image/x-icon',
  '.woff2': 'font/woff2'
}

function cors(res) {
  res.setHeader('Access-Control-Allow-Origin', '*')
  res.setHeader('Access-Control-Allow-Methods', 'GET,POST,PUT,DELETE,OPTIONS')
  res.setHeader('Access-Control-Allow-Headers', 'Content-Type,Authorization,X-FL-Request-Id')
}

function proxy(req, res, url) {
  const upstream = http.request({
    hostname: target.hostname,
    port: target.port,
    path: `${url.pathname}${url.search}`,
    method: req.method,
    headers: { ...req.headers, host: target.host }
  }, response => {
    cors(res)
    res.writeHead(response.statusCode || 502, response.headers)
    response.pipe(res)
  })
  upstream.on('error', error => {
    cors(res)
    res.writeHead(502, { 'Content-Type': 'application/json; charset=utf-8' })
    res.end(JSON.stringify({ code: 'FL100502', message: `网关不可达：${error.message}`, data: null }))
  })
  req.pipe(upstream)
}

async function sendFile(res, filePath, status = 200) {
  const data = await fs.promises.readFile(filePath)
  res.writeHead(status, {
    'Content-Type': MIME[path.extname(filePath)] || 'application/octet-stream',
    'Content-Length': data.length,
    'Cache-Control': 'no-cache'
  })
  res.end(data)
}

const server = http.createServer(async (req, res) => {
  const url = new URL(req.url || '/', `http://${req.headers.host || 'localhost'}`)
  cors(res)
  if (req.method === 'OPTIONS') {
    res.writeHead(204)
    res.end()
    return
  }
  if (target && url.pathname.startsWith('/api/')) {
    proxy(req, res, url)
    return
  }

  const requested = path.join(root, decodeURIComponent(url.pathname))
  if (!requested.startsWith(root)) {
    res.writeHead(403)
    res.end('forbidden')
    return
  }
  let filePath = requested
  try {
    const stat = await fs.promises.stat(filePath)
    if (stat.isDirectory()) {
      filePath = path.join(filePath, 'index.html')
    }
    await sendFile(res, filePath)
  } catch {
    if (path.extname(url.pathname) === '') {
      try {
        await sendFile(res, path.join(root, 'index.html'))
        return
      } catch {
        // 微应用产物（如组织人事 ESM）没有 index.html，按 404 返回而不是让进程退出
      }
    }
    res.writeHead(404)
    res.end('not found')
  }
})

server.listen(port, '0.0.0.0', () => {
  console.log(`[fl-web] ${root} -> http://localhost:${port}${target ? ` (api -> ${target.origin})` : ''}`)
})
