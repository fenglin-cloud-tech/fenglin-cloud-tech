// 知识库适配层
// 真实模式严格对齐 ecosystem/contracts/openapi/oac.yaml 的知识库接口：
//   GET  /api/oac/knowledge-spaces
//   GET  /api/oac/knowledge-spaces/{spaceId}/categories
//   GET  /api/oac/knowledge/articles?spaceId&categoryId&status&visibility&keyword&page&size
//   GET  /api/oac/knowledge/articles/{articleId}
//   POST /api/oac/knowledge/articles
//   PUT  /api/oac/knowledge/articles/{articleId}        标题/正文变更即升版
//   POST /api/oac/knowledge/articles/{articleId}/submit
//   POST /api/oac/knowledge/articles/{articleId}/publish
//   POST /api/oac/knowledge/articles/{articleId}/reject { reason }
//   GET  /api/oac/knowledge/articles/{articleId}/versions
//   GET  /api/oac/knowledge/articles/{articleId}/comments
//   POST /api/oac/knowledge/articles/{articleId}/comments { content }
// 演示模式沿用 mockTransport 的 /api/oac/knowledge/** 路径与既有出参，仅做展示层映射。
import {
  listOf,
  localIso,
  toParagraphs
} from './shared'

// 契约知识状态（DRAFT/IN_REVIEW/PUBLISHED/REJECTED）→ 界面审核状态口径
const STATUS_TO_VIEW = { IN_REVIEW: 'PENDING' }
const STATUS_TO_API = { PENDING: 'IN_REVIEW' }

function keywordsToTags(keywords) {
  if (Array.isArray(keywords)) {
    return keywords
  }
  return String(keywords || '')
    .split(/[，,]/)
    .map(item => item.trim())
    .filter(Boolean)
}

function tagsToKeywords(tags) {
  if (typeof tags === 'string') {
    return tags
  }
  return listOf(tags).join(',')
}

function mapAttachment(file) {
  return {
    id: file.id,
    name: file.name || file.fileName || '',
    size: Number(file.size ?? file.fileSize) || 0,
    contentType: file.contentType || file.mimeType || '',
    uploadedAt: localIso(file.uploadedAt || file.createdAt)
  }
}

function mapVersion(version, currentVersion) {
  const versionNo = Number(version.versionNo) || 1
  return {
    version: version.version ? String(version.version) : `v${versionNo}.0`,
    versionNo,
    note: version.note || version.changeNote || '',
    author: version.author || version.createdByName || version.createdBy || '',
    createdAt: localIso(version.createdAt),
    current: version.current === undefined
      ? (currentVersion ? versionNo === Number(currentVersion) : false)
      : Boolean(version.current)
  }
}

function mapComment(comment) {
  return {
    id: comment.id,
    author: comment.author || comment.authorName || comment.userName || '',
    at: localIso(comment.at || comment.createdAt),
    content: comment.content || ''
  }
}

export function mapArticle(item) {
  const versionNo = Number(item.versionNo ?? item.currentVersion) || 1
  const status = STATUS_TO_VIEW[item.status] || item.status || 'DRAFT'
  return {
    id: item.id,
    code: item.code || item.articleNo || '',
    spaceId: item.spaceId || item.space?.id || '',
    spaceName: item.spaceName || item.space?.name || '',
    categoryId: item.categoryId || item.category?.id || '',
    categoryName: item.categoryName || item.category?.name || '',
    title: item.title || '',
    summary: item.summary || '',
    status,
    visibility: item.visibility || 'DEPARTMENT',
    author: item.authorName || item.author || '',
    authorId: item.authorId || '',
    department: item.department || item.departmentName || item.departmentId || '',
    version: item.version ? String(item.version) : `v${versionNo}.0`,
    versionNo,
    publishedAt: localIso(item.publishedAt),
    updatedAt: localIso(item.updatedAt || item.createdAt),
    createdAt: localIso(item.createdAt),
    viewCount: Number(item.viewCount) || 0,
    reviewer: item.reviewerName || item.reviewer || '',
    reviewedAt: localIso(item.reviewedAt),
    reviewComment: item.rejectReason || item.reviewComment || '',
    tags: keywordsToTags(item.tags ?? item.keywords),
    content: toParagraphs(item.content),
    attachments: listOf(item.attachments).map(mapAttachment),
    versions: listOf(item.versions).map(version => mapVersion(version, versionNo)),
    comments: listOf(item.comments).map(mapComment),
    commentCount: Number(item.commentCount ?? listOf(item.comments).length) || 0
  }
}

function pageResult(page, mapper) {
  return {
    items: listOf(page?.items).map(mapper),
    total: Number(page?.total) || 0,
    page: Number(page?.page) || 1,
    size: Number(page?.size) || 20
  }
}

function contentText(content) {
  return Array.isArray(content) ? content.join('\n') : String(content || '')
}

export function createKnowledgeApi({ request, withQuery, mock = false }) {
  async function articleDetail(id) {
    if (mock) {
      const [detail, versions, comments] = await Promise.all([
        request(`/api/oac/knowledge/articles/${id}`),
        request(`/api/oac/knowledge/articles/${id}/versions`).catch(() => []),
        request(`/api/oac/knowledge/articles/${id}/comments`).catch(() => [])
      ])
      const mapped = mapArticle(detail)
      // 详情出参可能不带历史版本与评论，缺失时按 REST 子资源补齐
      if (!mapped.versions.length) {
        mapped.versions = listOf(versions).map(version => mapVersion(version))
      }
      if (!mapped.comments.length) {
        mapped.comments = listOf(comments).map(mapComment)
      }
      mapped.commentCount = mapped.comments.length
      return mapped
    }
    // 真实模式：契约详情自带版本、附件与评论
    const detail = await request(`/api/oac/knowledge/articles/${id}`)
    const mapped = mapArticle(detail)
    mapped.commentCount = mapped.comments.length
    return mapped
  }

  async function categoriesOfSpace(spaceId) {
    const list = await request(`/api/oac/knowledge-spaces/${spaceId}/categories`)
    return listOf(list).map(category => ({
      id: category.id,
      spaceId: category.spaceId || spaceId,
      name: category.name || '',
      articleCount: Number(category.articleCount) || 0
    }))
  }

  return {
    knowledgeSpaces: async () => {
      if (mock) {
        const list = await request('/api/oac/knowledge/spaces')
        return listOf(list).map(space => ({
          id: space.id,
          name: space.name || '',
          description: space.description || '',
          icon: space.icon || '',
          articleCount: Number(space.articleCount) || 0,
          categories: listOf(space.categories).map(category => ({
            id: category.id,
            spaceId: category.spaceId || space.id,
            name: category.name || '',
            articleCount: Number(category.articleCount) || 0
          }))
        }))
      }
      // 契约分类挂在空间子资源下，按空间逐个拉取后聚合
      const list = listOf(await request('/api/oac/knowledge-spaces'))
      const categories = await Promise.all(
        list.map(space => categoriesOfSpace(space.id).catch(() => []))
      )
      return list.map((space, index) => ({
        id: space.id,
        name: space.name || '',
        description: space.description || '',
        icon: '',
        articleCount: Number(space.articleCount) || 0,
        categories: categories[index]
      }))
    },

    knowledgeCategories: async (params = {}) => {
      if (mock) {
        const list = await request(withQuery('/api/oac/knowledge/categories', {
          spaceId: params.spaceId === 'ALL' ? undefined : params.spaceId
        }))
        return listOf(list).map(category => ({
          id: category.id,
          spaceId: category.spaceId || '',
          name: category.name || '',
          articleCount: Number(category.articleCount) || 0
        }))
      }
      if (params.spaceId && params.spaceId !== 'ALL') {
        return categoriesOfSpace(params.spaceId)
      }
      const spaces = listOf(await request('/api/oac/knowledge-spaces'))
      const groups = await Promise.all(
        spaces.map(space => categoriesOfSpace(space.id).catch(() => []))
      )
      return groups.flat()
    },

    knowledgeArticles: async (params = {}) => {
      if (mock) {
        const page = await request(withQuery('/api/oac/knowledge/articles', {
          spaceId: params.spaceId === 'ALL' ? undefined : params.spaceId,
          categoryId: params.categoryId === 'ALL' ? undefined : params.categoryId,
          status: params.status === 'ALL' ? undefined : params.status,
          visibility: params.visibility === 'ALL' ? undefined : params.visibility,
          keyword: params.keyword,
          sort: params.sort,
          page: params.page,
          size: params.size
        }))
        return pageResult(page, mapArticle)
      }
      const page = await request(withQuery('/api/oac/knowledge/articles', {
        spaceId: params.spaceId === 'ALL' ? undefined : params.spaceId,
        categoryId: params.categoryId === 'ALL' ? undefined : params.categoryId,
        status: params.status && params.status !== 'ALL'
          ? STATUS_TO_API[params.status] || params.status
          : undefined,
        visibility: params.visibility === 'ALL' ? undefined : params.visibility,
        // 契约列表接口的 keyword 覆盖标题/摘要/关键词/正文与当前版本正文
        keyword: params.keyword,
        page: params.page,
        size: params.size
      }))
      return pageResult(page, mapArticle)
    },

    knowledgeArticle: async id => articleDetail(id),

    createKnowledgeArticle: async body => {
      const created = await request('/api/oac/knowledge/articles', {
        method: 'POST',
        body: mock
          ? {
            spaceId: body.spaceId,
            categoryId: body.categoryId,
            title: body.title,
            summary: body.summary,
            content: contentText(body.content),
            visibility: body.visibility,
            tags: body.tags
          }
          : {
            spaceId: body.spaceId,
            categoryId: body.categoryId,
            title: body.title,
            summary: body.summary,
            content: contentText(body.content),
            keywords: tagsToKeywords(body.tags),
            visibility: body.visibility,
            changeNote: body.changeNote
          }
      })
      return articleDetail(created.id)
    },

    updateKnowledgeArticle: async (id, body) => {
      await request(`/api/oac/knowledge/articles/${id}`, {
        method: 'PUT',
        body: mock
          ? {
            title: body.title,
            summary: body.summary,
            categoryId: body.categoryId,
            content: contentText(body.content),
            visibility: body.visibility,
            tags: body.tags,
            changeNote: body.changeNote
          }
          : {
            spaceId: body.spaceId,
            categoryId: body.categoryId,
            title: body.title,
            summary: body.summary,
            content: contentText(body.content),
            keywords: tagsToKeywords(body.tags),
            visibility: body.visibility,
            changeNote: body.changeNote
          }
      })
      return articleDetail(id)
    },

    submitKnowledgeArticle: async id => {
      await request(`/api/oac/knowledge/articles/${id}/submit`, {
        method: 'POST',
        body: {}
      })
      return articleDetail(id)
    },

    reviewKnowledgeArticle: async ({ id, approved, comment }) => {
      if (mock) {
        await request(`/api/oac/knowledge/articles/${id}/review`, {
          method: 'POST',
          body: { approved, comment }
        })
        return articleDetail(id)
      }
      // 契约把审核拆为发布与驳回两个动作
      if (approved) {
        await request(`/api/oac/knowledge/articles/${id}/publish`, { method: 'POST' })
      } else {
        await request(`/api/oac/knowledge/articles/${id}/reject`, {
          method: 'POST',
          body: { reason: comment || '审核驳回' }
        })
      }
      return articleDetail(id)
    },

    addKnowledgeComment: async ({ id, content }) => {
      await request(`/api/oac/knowledge/articles/${id}/comments`, {
        method: 'POST',
        body: { content }
      })
      return articleDetail(id)
    }
  }
}
