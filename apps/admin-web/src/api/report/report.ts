import type { Paged } from "../types"
import type { PointRecord, RecordQuery, StatusExportQuery } from "./types"
import { download, get } from "../../utils/request"

/** 积分报表 REST 路径（契约见 docs/Easy-Points-API.md 3.4/3.5/11.5） */
export const ReportApi = {
  Records: "/admin/reports/point-records",
  RecordsXlsx: "/admin/reports/point-records.xlsx",
  /** 全员积分汇总导出（每人一行：姓名/实际积分/累计积分，累计倒序） */
  PointsSummaryXlsx: "/admin/reports/points-summary.xlsx",
  /** 全员积分明细导出（v4.7 新增：逐人逐条流水，列同个人明细 11 列，发生时间倒序） */
  RecordsAllXlsx: "/admin/reports/point-records-all.xlsx",
} as const

export type { PointRecord, RecordQuery, StatusExportQuery } from "./types"

/** 分页流水（3.4：支持月份/员工筛选） */
export function reportsPaged(params: RecordQuery): Promise<Paged<PointRecord>> {
  return get<Paged<PointRecord>>(ReportApi.Records, { ...params })
}

/**
 * 个人积分明细导出（3.5，v4.3 定稿：employeeId 必填；month 选填——缺省导出该员工全部月份流水）。
 * 列含可用/累计积分变动与完整备注，文件名由前端拼接。
 */
export function exportPointRecordsXlsx(params: RecordQuery & { employeeId: number | string; month?: string }): Promise<Blob> {
  return download(ReportApi.RecordsXlsx, { ...params })
}

/**
 * 全员积分汇总导出（11.5，v4.7 破坏性变更：status 必填，严格二选一 active/inactive，
 * 缺失/其他值后端 400「参数格式不合法」，无「全部」口径）。
 */
export function exportPointsSummaryXlsx(params: StatusExportQuery): Promise<Blob> {
  return download(ReportApi.PointsSummaryXlsx, { ...params })
}

/**
 * 全员积分明细导出（11.5，v4.7 新增端点）：status 必填（按员工当前状态判定）+ month 选填
 * （流水发生月份）；department_admin 辖内裁剪，文件名由前端拼接。
 */
export function exportPointRecordsAllXlsx(params: StatusExportQuery): Promise<Blob> {
  return download(ReportApi.RecordsAllXlsx, { ...params })
}
