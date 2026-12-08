<script setup lang="ts">
import { h, onMounted, reactive, ref } from "vue";
import { ElMessage, ElMessageBox } from "element-plus";
import type { UploadRequestOptions } from "element-plus";
import { API_BASE } from "../utils/request";
import {
  adjustGiftStock,
  createGift,
  deleteGift,
  mallGifts,
  mallGiftsPaged,
  publishGift,
  unpublishGift,
  updateGift,
  uploadGiftCover
} from "../api/mall/mall";
import type { Gift } from "../api/mall/types";
import { orders as fetchOrders } from "../api/order/order";
import type { Order } from "../api/order/types";
import { ORDER_STATUS_MAP, statusMeta } from "../utils/status";
import { formatTimeText } from "../utils/format";
import { apiErrorMsg } from "../utils/error";

const rows = ref<Gift[]>([]);
const loading = ref(false);
const page = ref(1);
const pageSize = ref(5);
const total = ref(0);

/** 礼品维度兑换记录抽屉（PRD 5.4：查看所有礼品兑换记录及审核状态） */
const recordsDrawer = reactive({ visible: false, loading: false, gift: null as Gift | null, rows: [] as Order[] });

const dialogVisible = ref(false);
const saving = ref(false);
const editId = ref<number | null>(null);
const coverImageUrl = ref("");
/** 新增时暂待上传的封面：礼品没有 ID 前先本地预览，保存拿到 ID 后自动上传 */
const pendingCover = ref<{ file: File; previewUrl: string } | null>(null);

const form = reactive({
  name: "",
  description: "",
  pointsCost: 0,
  stock: 0,
  limitPerUser: null as number | null,
  status: "inactive" as "active" | "inactive"
});

function clearPendingCover() {
  if (pendingCover.value) URL.revokeObjectURL(pendingCover.value.previewUrl);
  pendingCover.value = null;
}

function resetForm() {
  form.name = "";
  form.description = "";
  form.pointsCost = 0;
  form.stock = 0;
  form.limitPerUser = null;
  form.status = "inactive";
  coverImageUrl.value = "";
  clearPendingCover();
  editId.value = null;
}

function openCreate() {
  resetForm();
  dialogVisible.value = true;
}

function openEdit(row: Gift) {
  editId.value = row.id;
  form.name = row.name || "";
  form.description = row.description || "";
  form.pointsCost = Number(row.pointsCost || 0);
  form.stock = Number(row.stock || 0);
  form.limitPerUser = row.limitPerUser == null ? null : Number(row.limitPerUser);
  form.status = (String(row.status || "inactive") === "active" ? "active" : "inactive");
  coverImageUrl.value = row.coverImageUrl || "";
  clearPendingCover();
  dialogVisible.value = true;
}

function formatStatus(value: unknown) {
  if (value === "active") return "上架";
  if (value === "inactive") return "下架";
  return String(value || "");
}

async function load() {
  loading.value = true;
  try {
    const result = await mallGiftsPaged({ page: page.value, pageSize: pageSize.value });
    rows.value = result.data;
    total.value = result.meta.total;
  } catch (error) {
    ElMessage.error(apiErrorMsg(error, "加载礼品列表失败"));
  } finally {
    loading.value = false;
  }
}

/** 行内调库存（4.4：相对增减，正=补货、负=减库存；编辑礼品不改动库存） */
async function adjustStock(row: Gift) {
  let input: string;
  try {
    const result = await ElMessageBox.prompt(
      h("div", { class: "stock-adjust-message" }, [
        h("p", { class: "stock-adjust-current" }, ["当前库存：", h("strong", null, String(row.stock))]),
        h("p", { class: "stock-adjust-tip" }, "输入变化量：正数补货、负数减库存，如 +10 / -3")
      ]),
      `调整库存 · ${row.name}`,
      {
        confirmButtonText: "确认调整",
        cancelButtonText: "取消",
        inputPlaceholder: "例如：10 或 -3",
        inputValidator: (value: string) => {
          const delta = Number(String(value ?? "").trim());
          if (!Number.isInteger(delta) || delta === 0) return "请输入非零整数（正=补货，负=减库存）";
          if (row.stock + delta < 0) return `调整后库存不能为负（当前 ${row.stock}）`;
          return true;
        }
      }
    );
    input = String(result.value ?? "").trim();
  } catch {
    return; // 取消
  }
  const delta = Number(input);
  try {
    const updated = await adjustGiftStock(row.id, delta);
    ElMessage.success(`已调整库存：${row.stock} → ${updated.stock ?? row.stock + delta}`);
    await load();
  } catch (error) {
    ElMessage.error(apiErrorMsg(error, "调整库存失败"));
  }
}

/** 查看该礼品的全部兑换记录及审核状态（兑换接口暂无 giftId 筛选，前端过滤，量级小） */
async function openRecords(row: Gift) {
  recordsDrawer.gift = row;
  recordsDrawer.visible = true;
  recordsDrawer.loading = true;
  try {
    const all = await fetchOrders();
    recordsDrawer.rows = all.filter((item) => String(item.giftId ?? "") === String(row.id) || item.giftName === row.name);
  } finally {
    recordsDrawer.loading = false;
  }
}

async function publish(row: Gift) {
  try {
    await ElMessageBox.confirm(`确认上架「${row.name}」？`, "确认操作", { type: "warning" });
  } catch {
    return;
  }
  try {
    await publishGift(row.id);
    ElMessage.success("已上架");
    await load();
  } catch (error) {
    ElMessage.error(apiErrorMsg(error, "上架失败"));
  }
}

async function unpublish(row: Gift) {
  try {
    await ElMessageBox.confirm(`确认下架「${row.name}」？`, "确认操作", { type: "warning" });
  } catch {
    return;
  }
  try {
    await unpublishGift(row.id);
    ElMessage.success("已下架");
    await load();
  } catch (error) {
    ElMessage.error(apiErrorMsg(error, "下架失败"));
  }
}

/** 删除礼品（零订单物理删除；已有兑换订单后端 400「仅可下架」） */
async function remove(row: Gift) {
  try {
    await ElMessageBox.confirm(
      `确认删除礼品「${row.name}」？删除后不可恢复（已有兑换记录的礼品无法删除）。`,
      "删除礼品",
      { type: "warning", confirmButtonText: "确认删除", cancelButtonText: "取消" }
    );
  } catch {
    return;
  }
  try {
    await deleteGift(row.id);
    ElMessage.success("礼品已删除");
    // 删掉当前页最后一条时回退一页，避免停在空页
    if (rows.value.length === 1 && page.value > 1) page.value -= 1;
    await load();
  } catch (error) {
    ElMessage.error(apiErrorMsg(error, "删除失败"));
  }
}

type UploadHookError = Parameters<UploadRequestOptions["onError"]>[0];

function toUploadError(message: string): UploadHookError {
  return new Error(message) as unknown as UploadHookError;
}

async function uploadCover(options: UploadRequestOptions) {
  if (!editId.value) {
    // 新增：礼品还没有 ID，暂存文件 + 本地预览，保存成功后随 save() 自动上传
    clearPendingCover();
    const file = options.file as File;
    pendingCover.value = { file, previewUrl: URL.createObjectURL(file) };
    options.onSuccess?.(file);
    return;
  }
  try {
    const updated = await uploadGiftCover(editId.value, options.file);
    coverImageUrl.value = updated.coverImageUrl || "";
    options.onSuccess?.(updated);
    ElMessage.success("封面已更新");
    await load();
  } catch (error) {
    options.onError?.(toUploadError(apiErrorMsg(error, "上传失败")));
    ElMessage.error(apiErrorMsg(error, "上传失败"));
  }
}

async function save() {
  const name = String(form.name || "").trim();
  if (!name) return ElMessage.error("请填写礼品名称");
  if (!Number.isFinite(Number(form.pointsCost)) || Number(form.pointsCost) <= 0) return ElMessage.error("所需积分必须大于 0");
  if (!Number.isFinite(Number(form.stock)) || Number(form.stock) < 0) return ElMessage.error("库存不能为负数");
  saving.value = true;
  try {
    // 礼品名称唯一（含已下架礼品；编辑时排除自身），后端落地唯一约束见接口清单。
    // 列表已分页只含当前页，此处单独拉全量查重，避免跨页重名漏检
    const all = await mallGifts();
    const duplicate = all.find((row) => row.name.trim() === name && row.id !== editId.value);
    if (duplicate) return ElMessage.error(`礼品名称「${name}」已存在（含已下架礼品），请更换名称`);

    if (editId.value) {
      // 4.3 编辑不覆盖库存：stock 传打开弹窗时的原值（输入框已禁用不可改），新后端忽略、旧后端覆盖为相同值
      await updateGift(editId.value, {
        name,
        description: form.description.trim(),
        pointsCost: form.pointsCost,
        stock: form.stock,
        limitPerUser: form.limitPerUser,
        status: form.status
      });
      ElMessage.success("已保存");
    } else {
      const created = await createGift({
        name,
        description: form.description.trim(),
        pointsCost: form.pointsCost,
        stock: form.stock,
        limitPerUser: form.limitPerUser,
        status: form.status
      });
      // 新增时顺带选了封面：拿到礼品 ID 后立即补传（失败不回滚礼品，提示去编辑里重试）
      if (pendingCover.value) {
        try {
          await uploadGiftCover(created.id, pendingCover.value.file);
          ElMessage.success("礼品已创建，封面已上传");
        } catch {
          ElMessage.warning("礼品已创建，但封面上传失败，可在该礼品行「编辑」中重新上传");
        }
      } else {
        ElMessage.success("已创建");
      }
    }
    dialogVisible.value = false;
    resetForm();
    await load();
  } catch (error) {
    ElMessage.error(apiErrorMsg(error, "保存失败"));
  } finally {
    saving.value = false;
  }
}

onMounted(load);
</script>

<template>
  <div class="panel">
    <div class="panel-head">
      <span class="panel-bar" />
      <h3 class="panel-title">礼品管理</h3>
      <div class="panel-head-extra">
        <span class="panel-hint">支持新增 / 编辑 / 上下架 / 上传封面图</span>
        <el-button color="var(--color-primary)" @click="openCreate">新增礼品</el-button>
      </div>
    </div>

    <div class="panel-body">
      <el-table :data="rows" border v-loading="loading">
        <el-table-column label="封面" width="110">
          <template #default="{ row }">
            <el-image
              v-if="row.coverImageUrl"
              :src="`${API_BASE}${row.coverImageUrl}`"
              style="width: 80px; height: 80px; border-radius: 6px"
              fit="cover"
            />
            <el-tag v-else type="info">无</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="name" label="礼品" min-width="200" />
        <el-table-column label="描述" min-width="160" show-overflow-tooltip>
          <template #default="{ row }">{{ row.description || "—" }}</template>
        </el-table-column>
        <el-table-column prop="pointsCost" label="所需积分" width="120" />
        <el-table-column prop="stock" label="库存" width="100" />
        <el-table-column label="状态" width="120">
          <template #default="{ row }">
            <el-tag :type="row.status === 'active' ? 'success' : 'warning'">{{ formatStatus(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="limitPerUser" label="限购" width="100">
          <template #default="{ row }">{{ row.limitPerUser == null ? "不限" : `${row.limitPerUser} / 人` }}</template>
        </el-table-column>
        <el-table-column label="创建时间" width="180">
          <template #default="{ row }">{{ row.createdAt ? formatTimeText(row.createdAt) : "—" }}</template>
        </el-table-column>
        <el-table-column label="操作" width="460" fixed="right">
          <template #default="{ row }">
            <el-button size="small" @click="openEdit(row)">编辑</el-button>
            <el-button size="small" @click="adjustStock(row)">调库存</el-button>
            <el-button v-if="row.status !== 'active'" size="small" type="primary" plain @click="publish(row)">上架</el-button>
            <el-button v-else size="small" type="info" plain @click="unpublish(row)">下架</el-button>
            <el-button size="small" @click="openRecords(row)">兑换记录</el-button>
            <el-button size="small" type="danger" plain @click="remove(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>

      <div class="pagination-bar">
        <el-pagination
          background
          layout="total, prev, pager, next, jumper"
          :total="total"
          :page-size="pageSize"
          :current-page="page"
          @current-change="(p: number) => { page = p; load(); }"
        />
      </div>
    </div>
  </div>

  <!-- 礼品维度兑换记录 -->
  <el-drawer v-model="recordsDrawer.visible" size="40%" :title="`兑换记录 · ${recordsDrawer.gift?.name || ''}`">
    <el-table :data="recordsDrawer.rows" border v-loading="recordsDrawer.loading">
      <el-table-column label="员工" width="120">
        <template #default="{ row }">{{ row.employeeName || `员工(${row.employeeId})` }}</template>
      </el-table-column>
      <el-table-column label="消耗积分" width="110">
        <template #default="{ row }">
          <span style="color: var(--color-points-deduct); font-weight: 600">-{{ row.pointsCost }}</span>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="100">
        <template #default="{ row }">
          <el-tag :type="statusMeta(ORDER_STATUS_MAP, row.status).tag" effect="plain">
            {{ statusMeta(ORDER_STATUS_MAP, row.status).text }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="兑换时间" width="140">
        <template #default="{ row }">{{ formatTimeText(row.createdAt || row.updatedAt) || "—" }}</template>
      </el-table-column>
      <el-table-column label="处理备注" min-width="160" show-overflow-tooltip>
        <template #default="{ row }">{{ row.remark || "—" }}</template>
      </el-table-column>
    </el-table>
  </el-drawer>

  <el-dialog v-model="dialogVisible" :title="editId ? '编辑礼品' : '新增礼品'" width="520px">
    <el-form label-width="90px">
      <el-form-item label="礼品名称">
        <el-input v-model="form.name" placeholder="例如：京东购物卡 100 元" />
      </el-form-item>
      <el-form-item label="商品描述">
        <el-input
          v-model="form.description"
          type="textarea"
          :rows="3"
          maxlength="500"
          show-word-limit
          placeholder="选填，展示在员工端礼品卡片上（≤500 字）"
        />
      </el-form-item>
      <el-form-item label="所需积分">
        <el-input-number v-model="form.pointsCost" :min="1" :max="999999" style="width: 100%" />
      </el-form-item>
      <el-form-item label="库存">
        <el-input-number v-model="form.stock" :min="0" :max="999999" style="width: 100%" :disabled="!!editId" />
        <span v-if="editId" class="stock-hint">编辑礼品不改动库存，请使用列表中的「调库存」</span>
      </el-form-item>
      <el-form-item label="限购">
        <el-input-number v-model="form.limitPerUser" :min="1" :max="999999" style="width: 100%" placeholder="为空表示不限购" />
      </el-form-item>
      <el-form-item label="状态">
        <el-radio-group v-model="form.status">
          <el-radio-button value="inactive">下架</el-radio-button>
          <el-radio-button value="active">上架</el-radio-button>
        </el-radio-group>
      </el-form-item>

      <el-form-item label="封面图">
        <div style="display: flex; gap: 12px; align-items: center; flex-wrap: wrap">
          <el-image
            v-if="coverImageUrl || pendingCover"
            :src="coverImageUrl ? `${API_BASE}${coverImageUrl}` : pendingCover?.previewUrl"
            style="width: 84px; height: 84px; border-radius: 8px"
            fit="cover"
          />
          <el-upload
            :show-file-list="false"
            accept="image/*"
            :http-request="uploadCover"
          >
            <el-button>{{ editId ? "更换封面" : "选择封面图" }}</el-button>
          </el-upload>
          <el-tag v-if="!editId" type="info">{{ pendingCover ? "保存礼品时自动上传" : "选好后随保存一起上传" }}</el-tag>
        </div>
      </el-form-item>
    </el-form>

    <template #footer>
      <el-button
        @click="
          dialogVisible = false;
          resetForm();
        "
      >
        关闭
      </el-button>
      <el-button type="primary" :loading="saving" @click="save">保存</el-button>
    </template>
  </el-dialog>
</template>

<style scoped lang="scss">
// ==============================
// 面板基座
// ==============================
.panel {
  background: #fff;
  border-radius: 8px;
  border: 1px solid var(--color-border);
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

// ==============================
// 面板头部
// ==============================
.panel-head {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 14px 20px;
  background: var(--color-bg-page);
  border-bottom: 1px solid var(--color-border);
}

.panel-head-extra {
  margin-left: auto;
  display: flex;
  align-items: center;
  gap: 12px;
}

.panel-bar {
  width: 3px;
  height: 16px;
  border-radius: 2px;
  flex-shrink: 0;
  background: var(--color-primary);
}

.panel-title {
  margin: 0;
  font-size: 15px;
  font-weight: 600;
  color: var(--color-text-primary);
}

.panel-hint {
  font-size: 13px;
  color: var(--color-text-placeholder);
}

// ==============================
// 面板内容
// ==============================
.panel-body {
  padding: 20px;
}

.pagination-bar {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}

// 编辑弹窗：库存禁用提示
.stock-hint {
  display: block;
  margin-top: 4px;
  font-size: 12px;
  color: var(--color-text-placeholder);
}
</style>

<style lang="scss">
// 调库存弹窗提示（ElMessageBox 渲染在 body 下，需全局样式）：标题/当前库存/规则分行展示
.stock-adjust-message {
  .stock-adjust-current {
    margin: 0 0 4px;
    font-size: 13px;
    color: var(--color-text-secondary);

    strong {
      color: var(--color-primary);
      font-size: 15px;
    }
  }

  .stock-adjust-tip {
    margin: 0;
    font-size: 12px;
    color: var(--color-text-placeholder);
  }
}
</style>
