import { http } from './http'
import type { PageResult } from './article'

/** 后台评论巡查行：评论内容、评论人昵称与用户名、发表时间、所属攻略定位信息与两个删除旗标。 */
export interface AdminCommentCard {
  id: number
  content: string
  authorNickname: string | null
  authorUsername: string | null
  articleId: number | null
  articleTitle: string | null
  /** 所属攻略的五态状态：0 草稿 / 1 待审 / 2 通过 / 3 驳回 / 4 下架。 */
  articleStatus: number | null
  /** 所属攻略是否已逻辑删（1 是）：后台全集原则下带标注供溯源。 */
  articleDeleted: number
  /** 评论自身是否已逻辑删（1 是）。 */
  deleted: number
  createTime: string
}

export interface AdminCommentQuery {
  pageNum?: number
  pageSize?: number
  keyword?: string
}

/** 评论巡查分页：后台全集（含已删评论与已删攻略下的评论），关键词模糊匹配评论内容。 */
export async function pageAdminComments(
  query: AdminCommentQuery,
): Promise<PageResult<AdminCommentCard>> {
  return (await http.get('/admin/comment/page', {
    params: query,
  })) as unknown as PageResult<AdminCommentCard>
}

/** 删除违规评论：逻辑删，前台立即不可见且所属攻略评论数同步 −1；已删评论再删返回业务错误。 */
export async function deleteAdminComment(id: number): Promise<void> {
  await http.delete(`/admin/comment/${id}`)
}
