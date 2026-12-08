/**
 * 状态 → 中文文案 / Element Plus 语义标签 映射。
 * 语义色遵循 docs/admin-web-color-scheme.md 第 4 节：通过=success、驳回=danger、待处理=warning、中性=info。
 * tag 取值："success" | "warning" | "danger" | "info" | "primary"
 */

export type TagType = "success" | "warning" | "danger" | "info" | "primary"

export interface StatusMeta {
  text: string
  tag: TagType
}

/** 审核三态（PRD 3.2：待审核/审核通过/审核驳回）——新模块（任务/积分申请/兑换审核 Tab）统一使用 */
export const REVIEW_STATUS_MAP: Record<string, StatusMeta> = {
  pending_review: { text: "待审核", tag: "warning" },
  approved: { text: "审核通过", tag: "success" },
  rejected: { text: "已驳回", tag: "danger" },
}

/** 订单状态映射（契约 4.10/4.11 三态状态机：审核通过即闭环终点，无发货/取消） */
export const ORDER_STATUS_MAP: Record<string, StatusMeta> = {
  pending_review: { text: "待审核", tag: "warning" },
  approved: { text: "审核通过", tag: "success" },
  rejected: { text: "已驳回", tag: "danger" },
}

/** 申诉状态（契约 7.3 一级三态：pending_review/approved/rejected）。旧两级五值仅作过渡期只读归一展示 */
export const APPEAL_STATUS_MAP: Record<string, StatusMeta> = {
  pending_review: { text: "待审核", tag: "warning" },
  approved: { text: "审核通过", tag: "success" },
  rejected: { text: "已驳回", tag: "danger" },
  // 旧两级状态（部门/人事）遗留值 → 归一映射，新后端不会产生
  pending_department_review: { text: "待审核", tag: "warning" },
  pending_hr_review: { text: "待审核", tag: "warning" },
  department_approved: { text: "审核通过", tag: "success" },
  hr_approved: { text: "审核通过", tag: "success" },
}

/** 礼品上下架状态（2026-12-08 配色对齐操作按钮：上架=primary 蓝、下架=info 灰；文案=状态描述「上架中/下架中」，操作按钮才是动作动词） */
export const GIFT_STATUS_MAP: Record<string, StatusMeta> = {
  active: { text: "上架中", tag: "primary" },
  inactive: { text: "下架中", tag: "info" },
}

/** 任务发布状态（2026-12-08 口径：状态描述带「中」=发布中/取消中，标签色对齐操作按钮：发布=primary 蓝、取消=info 灰；操作按钮为动作动词 发布/取消） */
export const TASK_STATUS_MAP: Record<string, StatusMeta> = {
  published: { text: "发布中", tag: "primary" },
  unpublished: { text: "取消中", tag: "info" },
}

/** 员工任务记录状态（PRD 4.3：领取→进行中→提交→待审核→通过/驳回） */
export const TASK_RECORD_STATUS_MAP: Record<string, StatusMeta> = {
  in_progress: { text: "进行中", tag: "info" },
  pending_review: { text: "待审核", tag: "warning" },
  approved: { text: "已通过", tag: "success" },
  rejected: { text: "已驳回", tag: "danger" },
}

/** 投票状态（P1 投票管理使用） */
export const VOTE_STATUS_MAP: Record<string, StatusMeta> = {
  not_started: { text: "未开始", tag: "info" },
  in_progress: { text: "进行中", tag: "warning" },
  ended: { text: "已结束", tag: "success" },
}

/** 积分流水类型 → 文案（加分绿/扣分红等语义色见配色规范第 6 节） */
export const POINT_TYPE_MAP: Record<string, StatusMeta> = {
  reward: { text: "加分", tag: "success" },
  penalty: { text: "扣分", tag: "danger" },
  performance: { text: "绩效", tag: "info" },
  exchange: { text: "兑换", tag: "info" },
  refund: { text: "退分", tag: "primary" },
  reversal: { text: "冲正", tag: "warning" },
}

/** 查表兜底：未知 key 原样返回文本 + info 标签 */
export function statusMeta(map: Record<string, StatusMeta>, key: string | null | undefined): StatusMeta {
  const value = String(key ?? "")
  return map[value] || { text: value, tag: "info" }
}
