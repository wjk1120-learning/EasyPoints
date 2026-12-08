/** task 域类型：任务大厅（契约见 docs/Easy-Points-API.md 5.1~5.2b，status 为个人视角状态） */

export interface Task {
  id: number | string
  name?: string
  /** 任务名称（title 为小程序契约别名，=name） */
  title?: string
  description?: string
  summary?: string
  /** open/locked/in_progress/pending_review/approved/rejected（个人视角；locked=可见但不可领：范围外或名额已满，v4.5） */
  status?: string
  statusText?: string
  rewardPoints?: number
  points?: number
  /** 截止日 yyyy-MM-dd（null=长期有效） */
  deadline?: string
  dueAt?: string
  deadlineAt?: string
  /** 领取人数上限（v4.5：null=不限；scope=all 行带出，mine 行无） */
  maxClaimers?: number | null
  /** 有效领取数（v4.5：占用口径=状态≠rejected，驳回释放名额；scope=all 行带出，mine 行无） */
  claimedCount?: number
  /** 当前员工是否可领取（v4.5 后端派生：未领取+部门在范围内+未满员；一票否决字段） */
  claimable?: boolean
  /** 不可领取原因（v4.5：claimable=false 时 out_of_scope=不在可领取范围 / full=名额已满；可领取为 null） */
  claimDisabledReason?: "full" | "out_of_scope" | string
  canSubmit?: boolean
  result?: string
  submitContent?: string
  createdAt?: string
  updatedAt?: string
}

/** 领取记录行（契约 5.3：GET /miniapp/task-claims，含任务快照；id 即申诉 task_claim 的 targetId） */
export interface TaskClaim {
  /** 领取记录 ID（task_claims 主键） */
  id: number | string
  /** 所属任务 ID */
  taskId: number | string
  employeeId?: number | string
  status?: string
  statusText?: string
  taskName?: string
  employeeName?: string
  rewardPoints?: number
  submittedText?: string
  evidenceImages?: string[] | string
  /** 审核备注（驳回原因） */
  reviewRemark?: string
  reviewedAt?: string
  submittedAt?: string
  createdAt?: string
  updatedAt?: string
}
