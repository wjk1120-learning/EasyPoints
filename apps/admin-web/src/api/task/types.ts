/** task 域类型：任务发布与员工任务成果审核（契约见 docs/Easy-Points-API.md 5.5~5.11） */

/** 任务（管理员发布；发布后员工端任务大厅可见；新建默认 unpublished=取消状态） */
export interface Task {
  id: number
  name: string
  description: string
  /** 奖励积分（>0，审核通过后双积分到账） */
  rewardPoints: number
  /** 完成要求说明 */
  requirement: string
  /** 截止日 YYYY-MM-DD（映射 validUntil=当日 23:59:59；空串/null=长期有效） */
  deadline: string
  /** published=发布中 / unpublished=取消中（取消发布对用户端隐藏，记录保留）；deleted 为内部软删值 */
  status: "published" | "unpublished" | string
  /** 领取人数上限（v4.5：null=不限；先到先得，审核驳回释放名额） */
  maxClaimers?: number | null
  /** 创建管理员 */
  createdBy?: number
  createdAt?: string
  updatedAt?: string
}

/** 新增/编辑任务参数（5.6/5.7：deadline 由页面必填；status 缺省时后端默认取消状态，编辑时后端忽略该字段） */
export interface TaskPayload {
  name: string
  description: string
  rewardPoints: number
  deadline: string
  requirement: string
  /** published=立即发布 / unpublished=取消（5.6 可选入参；缺省由后端默认 unpublished） */
  status?: string
  /** 可领取部门 ID 列表（v4.5：空数组/不传=全员可领取；编辑为整体替换语义，必须随表单提交，漏传会清空范围） */
  departmentIds?: number[]
  /** 领取人数上限（v4.5：null/不传=不限；非空须 ≥1；编辑为整体替换语义） */
  maxClaimers?: number | null
}

/** 管理端任务详情（5.5b/v4.5：Task 行 + 部门范围回显，编辑弹窗专用；列表行不含范围字段） */
export interface AdminTaskDetail extends Task {
  /** 部门范围 ID（空数组=全员可领取；编辑时整体重建） */
  departmentIds?: number[]
  /** 部门范围名称（与 departmentIds 顺序一致，回显展示用） */
  departmentNames?: string[]
}

/** 员工任务记录（5.10：领取 → 进行中 → 提交成果（待审核）→ 通过/驳回） */
export interface EmployeeTask {
  id: number
  taskId: number
  /** 任务名称快照（join tasks 带出） */
  taskName?: string
  /** 奖励积分快照 */
  rewardPoints?: number
  employeeId: number
  employeeName?: string
  /** in_progress=进行中 / pending_review=待审核 / approved=已通过 / rejected=已驳回 */
  status: "in_progress" | "pending_review" | "approved" | "rejected" | string
  /** 成果说明（提交后有值） */
  submissionText?: string
  /** 佐证图 URL 数组 */
  submissionImages?: string[]
  submittedAt?: string
  /** 审核管理员 */
  reviewerId?: number
  reviewedAt?: string
  /** 审核意见：驳回必填（PRD 3.2） */
  reviewRemark?: string
  createdAt?: string
  updatedAt?: string
}

/** 员工任务记录查询参数（5.10，均选填） */
export interface TaskRecordQuery {
  page?: number
  pageSize?: number
  status?: string
  taskId?: number | string
  employeeId?: number | string
  createdAfter?: string
  createdBefore?: string
}

/** 任务成果审核参数（5.11：通过→type=performance 流水双积分入账；驳回 remark 必填，驳回后员工可申诉） */
export interface TaskRecordReviewPayload {
  status: "approved" | "rejected"
  remark: string
}
