<template>
  <div class="page-root">
    <div class="att-head">
      <a-tabs v-model:active-key="tab" class="tabs">
        <a-tab-pane v-if="canArchive" key="archive" tab="薪资档案" />
        <a-tab-pane key="payroll" :tab="store.permName('payroll', '薪资管理')" />
        <a-tab-pane v-if="canChange" key="change" :tab="store.permName('payroll:change:manage', '薪资异动')" />
        <a-tab-pane v-if="canSocial" key="social" :tab="store.permName('payroll:social:manage', '社保配置')" />
      </a-tabs>
    </div>

    <!-- ============ 薪资档案 ============ -->
    <template v-if="tab === 'archive' && canArchive">
      <div class="toolbar">
        <div class="toolbar-left">
          <a-input v-model:value="archiveKeyword" allow-clear placeholder="姓名 / 工号" style="width: 200px" @press-enter="reloadArchive" />
          <a-button @click="reloadArchive"><template #icon><reload-outlined /></template>刷新</a-button>
        </div>
        <div class="toolbar-right">
          <a-button type="primary" @click="openArchive()"><template #icon><plus-outlined /></template>新增档案</a-button>
        </div>
      </div>
      <section class="panel ft-grow">
        <div class="panel-body table-body ft-scroll ft-bottom">
          <a-table class="ft-table" :columns="archiveColumns" :data-source="archiveRows" :loading="archiveLoading"
            row-key="id" size="middle" :pagination="archivePagination" @change="onArchiveChange">
            <template #bodyCell="{ column, record }">
              <template v-if="column.key === 'department'">
                <span class="cell-ellipsis">{{ orgNameByCode(record.orgCode) }}</span>
              </template>
              <template v-if="column.key === 'salary'">
                <span v-if="record.salaryMasked && !archivePlain[record.id]">*** / *** / *** / *** / ***</span>
                <span v-else>{{ money(plainSalary(record).baseSalary) }} / {{ money(plainSalary(record).positionSalary) }} / {{ money(plainSalary(record).allowance) }} / {{ money(plainSalary(record).performanceSalary) }} / {{ money(plainSalary(record).senioritySalary) }}</span>
              </template>
              <template v-if="column.key === 'bank'">{{ bankDisplay(record) }}</template>
              <template v-if="column.key === 'status'">
                <a-tag :color="record.employmentStatus === 'LEFT' || record.status === 'INACTIVE' ? 'red' : 'green'">
                  {{ record.statusText || (record.employmentStatus === 'LEFT' || record.status === 'INACTIVE' ? '已离职' : '在职') }}
                </a-tag>
              </template>
              <template v-if="column.key === 'approvalStatus'">
                <a-tag :color="approvalTagColor(record.approvalStatus)">{{ record.approvalStatusText || '草稿' }}</a-tag>
              </template>
              <template v-if="column.key === 'action'">
                <a-space :size="8">
                  <a @click="openArchiveView(record)">查看</a>
                  <a v-if="record.salaryMasked && canSensitive" @click="revealArchive(record)">{{ archivePlain[record.id] ? '隐藏薪资' : '查看薪资' }}</a>
                  <a v-if="record.canEdit" @click="openArchive(record)">编辑</a>
                  <a v-if="record.canChange" @click="openArchive(record, true)">变更</a>
                  <a v-if="record.canSubmit && canArchiveSubmit" @click="submitArchive(record)">提交审批</a>
                  <a v-if="record.canWithdraw" @click="withdrawArchive(record)">撤回</a>
                  <a v-if="record.approvalStatus && record.approvalStatus !== 'DRAFT'" @click="openArchiveApproval(record)">查看审批</a>
                </a-space>
              </template>
            </template>
          </a-table>
        </div>
      </section>
    </template>

    <!-- ============ 薪资核算 ============ -->
    <template v-if="tab === 'payroll'">
      <div class="toolbar">
        <div class="toolbar-left">
          <a-input v-model:value="keyword" allow-clear placeholder="单号 / 标题" style="width: 190px" @press-enter="reload" />
          <a-input v-model:value="period" allow-clear placeholder="核算月份 yyyy-MM" style="width: 160px" @press-enter="reload" />
          <a-select v-model:value="status" allow-clear placeholder="状态" style="width: 130px" :options="statusOptions" @change="reload" />
          <a-button @click="reload"><template #icon><reload-outlined /></template>刷新</a-button>
        </div>
        <div class="toolbar-right">
          <a-button v-if="canCreate" type="primary" @click="openPayroll()"><template #icon><plus-outlined /></template>新建核算单</a-button>
        </div>
      </div>
      <section class="panel ft-grow">
        <div class="panel-body table-body ft-scroll ft-bottom">
          <a-table class="ft-table" :columns="payrollColumns" :data-source="rows" :loading="loading"
            row-key="id" size="middle" :pagination="pagination" @change="onTableChange">
            <template #bodyCell="{ column, record }">
              <template v-if="column.key === 'status'">
                <a-tag :color="statusColor(record.status)">{{ statusName(record.status) }}</a-tag>
              </template>
              <template v-if="column.key === 'finance'">
                <a-tag v-if="record.financeStatus === 'SUCCESS'" color="green">已发放</a-tag>
                <a-tag v-else-if="record.financeStatus === 'FAILED' || record.financeStatus === 'FINANCE_FAILED'" color="red">失败</a-tag>
                <a-tag v-else-if="record.financeStatus === 'PENDING'" color="processing">处理中</a-tag>
                <a-tag v-else color="default">未开始</a-tag>
              </template>
              <template v-if="column.key === 'action'">
                <a-space :size="8">
                  <a @click="openDetail(record)">查看</a>
                  <a v-if="record.canSubmit" @click="submit(record)">{{ store.permName('payroll:submit', '提交审批') }}</a>
                  <a v-if="record.canWithdraw" @click="withdraw(record)">{{ store.permName('payroll:withdraw', '撤回') }}</a>
                  <a v-if="record.canApprovalDetail && canApprovalDetail" @click="openApproval(record)">
                    {{ store.permName('payroll:approval-detail', '查看审批') }}
                  </a>
                  <a v-if="record.status === 'FINANCE_FAILED'" @click="retry(record)">重试财务</a>
                  <a v-if="record.canDelete" style="color:#ff4d4f" @click="removePayroll(record)">删除</a>
                </a-space>
              </template>
            </template>
          </a-table>
        </div>
      </section>
    </template>

    <!-- ============ 薪资异动 ============ -->
    <template v-if="tab === 'change' && canChange">
      <div class="toolbar">
        <div class="toolbar-left">
          <a-input v-model:value="changeKeyword" allow-clear placeholder="姓名 / 工号 / 事由" style="width: 200px" @press-enter="reloadChanges" />
          <a-input v-model:value="changePeriod" allow-clear placeholder="归属月份 yyyy-MM" style="width: 160px" @press-enter="reloadChanges" />
          <a-select v-model:value="changeStatus" allow-clear placeholder="状态" style="width: 120px" :options="changeStatusOptions" @change="reloadChanges" />
          <a-button @click="reloadChanges"><template #icon><reload-outlined /></template>刷新</a-button>
        </div>
        <div class="toolbar-right">
          <a-button type="primary" @click="openChange()"><template #icon><plus-outlined /></template>新增异动</a-button>
        </div>
      </div>
      <section class="panel ft-grow">
        <div class="panel-body table-body ft-scroll ft-bottom">
          <a-table class="ft-table" :columns="changeColumns" :data-source="changeRows" :loading="changeLoading"
            row-key="id" size="middle" :pagination="changePagination" @change="onChangeTable">
            <template #bodyCell="{ column, record }">
              <template v-if="column.key === 'amount'">
                <span :style="{ color: record.type === 'DEDUCT' ? '#cf1322' : '#3f8600' }">
                  {{ record.type === 'DEDUCT' ? '-' : '+' }}{{ money(record.amount) }}
                </span>
              </template>
              <template v-if="column.key === 'status'">
                <a-tag :color="changeStatusColor(record.status)">{{ changeStatusName(record.status) }}</a-tag>
              </template>
              <template v-if="column.key === 'action'">
                <a-space :size="8">
                  <a v-if="record.canSubmit" @click="submitChange(record)">提交审批</a>
                  <a v-if="record.canWithdraw" @click="withdrawChange(record)">撤回</a>
                  <a v-if="record.canApprovalDetail" @click="openChangeApproval(record)">查看审批</a>
                  <a v-if="['DRAFT','REJECTED','ACTIVE'].includes(record.status)" @click="openChange(record)">编辑</a>
                  <a v-if="record.status === 'ACTIVE'" @click="voidChange(record)">作废</a>
                  <a v-if="record.canDelete" style="color:#ff4d4f" @click="removeChange(record)">删除</a>
                  <span v-if="record.status === 'APPLIED'" class="muted">已并入 {{ record.appliedPayrollNo }}</span>
                </a-space>
              </template>
            </template>
          </a-table>
        </div>
      </section>
    </template>

    <!-- ============ 社保配置 ============ -->
    <template v-if="tab === 'social' && canSocial">
      <div class="toolbar">
        <div class="toolbar-left">
          <a-input v-model:value="socialKeyword" allow-clear placeholder="城市 / 部门 / 编码" style="width: 200px" @press-enter="reloadSocial" />
          <a-select v-model:value="socialStatus" allow-clear placeholder="状态" style="width: 120px" :options="socialStatusOptions" @change="reloadSocial" />
          <a-button @click="reloadSocial"><template #icon><reload-outlined /></template>刷新</a-button>
        </div>
        <div class="toolbar-right">
          <a-button type="primary" @click="openSocial()"><template #icon><plus-outlined /></template>新增配置</a-button>
        </div>
      </div>
      <section class="panel ft-grow">
        <div class="panel-body table-body ft-scroll ft-bottom">
          <a-table class="ft-table" :columns="socialColumns" :data-source="socialRows" :loading="socialLoading"
            row-key="id" size="middle" :pagination="socialPagination" @change="onSocialTable">
            <template #bodyCell="{ column, record }">
              <template v-if="column.key === 'city'">{{ record.city || '—' }}</template>
              <template v-if="column.key === 'base'">{{ money(record.base) }}</template>
              <template v-if="column.key === 'scope'">
                {{ record.orgCode ? `${record.orgName || record.orgCode}（${record.orgCode}）` : '所有' }}
              </template>
              <template v-if="column.key === 'rates'">{{ (Number(record.totalRate || 0) * 100).toFixed(2) }}%</template>
              <template v-if="column.key === 'socialAmount'">{{ money(record.socialAmount) }}</template>
              <template v-if="column.key === 'socialDetail'">{{ record.socialDetail || '—' }}</template>
              <template v-if="column.key === 'status'">
                <a-tag :color="record.status === 'ACTIVE' ? 'green' : 'default'">
                  {{ record.status === 'ACTIVE' ? '启用' : '停用' }}
                </a-tag>
              </template>
              <template v-if="column.key === 'action'">
                <a-space :size="8">
                  <template v-if="!record.orgCode"><span class="muted">内置基础配置</span></template>
                  <template v-else>
                    <a @click="openSocial(record)">编辑</a>
                    <a @click="toggleSocialStatus(record)">{{ record.status === 'ACTIVE' ? '停用' : '启用' }}</a>
                    <a style="color:#ff4d4f" @click="removeSocial(record)">删除</a>
                  </template>
                </a-space>
              </template>
            </template>
          </a-table>
        </div>
      </section>
    </template>

    <!-- ============ 档案查看抽屉（只读，薪资明文走敏感接口 + 审计） ============ -->
    <a-drawer v-model:open="archiveViewDrawer" title="查看薪资档案" :width="640" @close="archiveViewDrawer = false">
      <a-spin :spinning="archiveViewLoading">
        <template v-if="archiveViewData">
          <a-descriptions :column="2" bordered size="small">
            <a-descriptions-item label="工号">{{ archiveViewData.empNo || '—' }}</a-descriptions-item>
            <a-descriptions-item label="姓名">{{ archiveViewData.name || '—' }}</a-descriptions-item>
            <a-descriptions-item label="部门">{{ archiveViewData.orgName || archiveViewData.orgCode || '—' }}</a-descriptions-item>
            <a-descriptions-item label="状态">{{ archiveViewData.statusText || (archiveViewData.employmentStatus === 'LEFT' ? '已离职' : '在职') }}</a-descriptions-item>
          </a-descriptions>
          <h4 class="sec-title">薪资组成（元）</h4>
          <a-descriptions :column="2" bordered size="small">
            <a-descriptions-item label="基本工资">{{ money(archiveViewData.baseSalary) }}</a-descriptions-item>
            <a-descriptions-item label="岗位工资">{{ money(archiveViewData.positionSalary) }}</a-descriptions-item>
            <a-descriptions-item label="补贴">{{ money(archiveViewData.allowance) }}</a-descriptions-item>
            <a-descriptions-item label="绩效">{{ money(archiveViewData.performanceSalary) }}</a-descriptions-item>
            <a-descriptions-item label="工龄">{{ money(archiveViewData.senioritySalary) }}</a-descriptions-item>
            <a-descriptions-item label="生效日期">{{ archiveViewData.effectiveFrom || '—' }}</a-descriptions-item>
          </a-descriptions>
          <h4 class="sec-title">工资卡信息</h4>
          <a-descriptions :column="1" bordered size="small">
            <a-descriptions-item label="工资卡号">{{ archiveViewData.bankAccount || '—' }}</a-descriptions-item>
            <a-descriptions-item label="开户行">{{ archiveViewData.bankName || '—' }}</a-descriptions-item>
            <a-descriptions-item label="支行">{{ archiveViewData.bankBranch || '—' }}</a-descriptions-item>
          </a-descriptions>
          <h4 class="sec-title">审批信息</h4>
          <a-descriptions :column="2" bordered size="small">
            <a-descriptions-item label="审批状态">
              <a-tag :color="approvalTagColor(archiveViewData.approvalStatus)">{{ archiveViewData.approvalStatusText || '草稿' }}</a-tag>
            </a-descriptions-item>
            <a-descriptions-item label="提交人">{{ archiveViewData.applicantName || '—' }}</a-descriptions-item>
            <a-descriptions-item label="变更事由" :span="2">{{ archiveViewData.changeRemark || '—' }}</a-descriptions-item>
          </a-descriptions>
        </template>
      </a-spin>
      <template #footer>
        <a-button @click="archiveViewDrawer = false">关闭</a-button>
      </template>
    </a-drawer>

    <!-- ============ 档案编辑抽屉 ============ -->
    <a-drawer v-model:open="archiveDrawer"
      :title="archiveChangeMode ? '发起薪资档案变更' : (archiveForm.id ? '编辑薪资档案' : '新增薪资档案')"
      :width="520" @close="archiveDrawer = false">
      <a-form layout="vertical">
        <a-form-item label="员工">
          <a-select v-model:value="archiveForm.employeeId" show-search :options="employeeOptions"
            :filter-option="filterOption" placeholder="选择员工" :disabled="!!archiveForm.id"
            @change="onArchiveEmployeeChange" />
        </a-form-item>
        <a-row :gutter="12">
          <a-col :span="12"><a-form-item label="基本工资"><a-input-number v-model:value="archiveForm.baseSalary" :min="0" :precision="2" style="width:100%" /></a-form-item></a-col>
          <a-col :span="12"><a-form-item label="岗位工资"><a-input-number v-model:value="archiveForm.positionSalary" :min="0" :precision="2" style="width:100%" /></a-form-item></a-col>
          <a-col :span="12"><a-form-item label="补贴"><a-input-number v-model:value="archiveForm.allowance" :min="0" :precision="2" style="width:100%" /></a-form-item></a-col>
          <a-col :span="12"><a-form-item label="绩效"><a-input-number v-model:value="archiveForm.performanceSalary" :min="0" :precision="2" style="width:100%" /></a-form-item></a-col>
          <a-col :span="12"><a-form-item label="工龄"><a-input-number v-model:value="archiveForm.senioritySalary" :min="0" :precision="2" style="width:100%" /></a-form-item></a-col>
          <a-col :span="12"><a-form-item label="生效日期"><a-date-picker v-model:value="archiveForm.effectiveFrom" value-format="YYYY-MM-DD" style="width:100%" /></a-form-item></a-col>
        </a-row>
        <a-form-item label="工资卡号"><a-input v-model:value="archiveForm.bankAccount" placeholder="选择员工后自动从员工档案带出，可修改" /></a-form-item>
        <a-form-item label="开户行"><a-select v-model:value="archiveForm.bankName" :options="bankOptions" show-search
          option-filter-prop="label" allow-clear placeholder="选择银行" style="width:100%" /></a-form-item>
        <a-form-item v-if="archiveChangeMode" label="变更事由" required>
          <a-textarea v-model:value="archiveForm.changeRemark" :rows="2" placeholder="请填写本次变更原因" />
        </a-form-item>
      </a-form>
      <template #footer>
        <a-space>
          <a-button @click="archiveDrawer = false">取消</a-button>
          <a-button v-if="!archiveChangeMode" :loading="saving" @click="saveArchive">保存草稿</a-button>
          <a-button v-if="!archiveChangeMode" type="primary" :loading="saving" @click="saveArchive(true)">保存并提交审批</a-button>
          <a-button v-if="archiveChangeMode" type="primary" :loading="saving" @click="saveArchive(true)">提交变更审批</a-button>
        </a-space>
      </template>
    </a-drawer>

    <!-- ============ 核算单编辑抽屉 ============ -->
    <a-drawer v-model:open="formDrawer" :title="form.id ? '编辑核算单' : '新建核算单'" :width="1020" @close="formDrawer = false">
      <a-form layout="vertical">
        <a-row :gutter="12">
          <a-col :span="8"><a-form-item label="核算月份"><a-input v-model:value="form.period" placeholder="yyyy-MM" /></a-form-item></a-col>
          <a-col :span="16"><a-form-item label="标题"><a-input v-model:value="form.title" placeholder="如 2026-12 薪资核算" /></a-form-item></a-col>
        </a-row>
      </a-form>
      <div class="items-head">
        <span>薪资明细</span>
        <a-space>
          <a-button size="small" type="primary" @click="fillFromArchive"><template #icon><import-outlined /></template>从薪资档案带入</a-button>
        </a-space>
      </div>
      <a-table :columns="itemColumns" :data-source="form.items" row-key="rowKey" size="small" :pagination="false" :scroll="{ x: 2000 }">
        <template #bodyCell="{ column, record, index }">
          <template v-if="column.key === 'employee'">
            <a-select v-model:value="record.employeeId" show-search :options="employeeOptions" :filter-option="filterOption"
              placeholder="选择员工" style="width:150px" @change="onItemEmployee(record)" />
          </template>
          <template v-else-if="['base','position','allowance','performance','seniority','social','tax','otherDeduct'].includes(column.key)">
            <a-input-number v-model:value="record[column.key]" :min="0" :precision="2" style="width:88px"
              :placeholder="['social','tax'].includes(column.key) ? '自动' : ''" @change="recalc(record)" />
          </template>
          <template v-else-if="column.key === 'socialDetail'">
            <span :title="record.socialDetail" class="cell-ellipsis">{{ record.socialDetail || '—' }}</span>
          </template>
          <template v-else-if="column.key === 'bonus'">
            <a-input-number v-model:value="record.bonus" :min="0" :precision="2" style="width:88px" @change="recalc(record)" />
          </template>
          <template v-else-if="column.key === 'adjustment'">
            <a-input-number v-model:value="record.adjustment" :precision="2" style="width:88px" @change="recalc(record)" />
          </template>
          <template v-else-if="column.key === 'changeRemark'">
            <span :title="record.changeRemark" class="cell-ellipsis">{{ record.changeRemark || '—' }}</span>
          </template>
          <template v-else-if="column.key === 'attendance'">
            {{ record.actualDays ?? 0 }} / {{ record.shouldDays ?? 0 }} 天 · 缺勤 {{ record.absentMinutes ?? 0 }} 分钟
          </template>
          <template v-else-if="column.key === 'attendanceDeduct'">
            <span :title="record.attendanceConfirmed === 1 ? '月度考勤已确认' : '月度考勤未确认'">
              {{ money(record.attendanceDeduct) }}{{ record.attendanceConfirmed === 1 ? '' : ' *' }}
            </span>
          </template>
          <template v-else-if="column.key === 'gross'">{{ money(record.gross) }}</template>
          <template v-else-if="column.key === 'net'">{{ money(record.net) }}</template>
          <template v-else-if="column.key === 'action'"><a style="color:#ff4d4f" @click="removeItem(index)">删除</a></template>
        </template>
      </a-table>
      <div class="totals">
        <span>人数：<b>{{ form.items.length }}</b></span>
        <span>应发合计：<b>{{ money(totals.gross) }}</b></span>
        <span>扣款合计：<b>{{ money(totals.deduct) }}</b></span>
        <span>实发合计：<b>{{ money(totals.net) }}</b></span>
      </div>
      <template #footer>
        <a-space><a-button @click="formDrawer = false">取消</a-button>
          <a-button type="primary" :loading="saving" @click="savePayroll">保存</a-button></a-space>
      </template>
    </a-drawer>

    <!-- ============ 社保配置编辑抽屉 ============ -->
    <a-drawer v-model:open="socialDrawer" :title="socialForm.id ? '编辑社保配置' : '新增社保配置'" :width="640" @close="socialDrawer = false">
      <a-form layout="vertical">
        <a-row :gutter="12">
          <a-col :span="12"><a-form-item label="参保城市（必填）">
            <a-select v-model:value="socialForm.city" show-search :options="cityOptions"
              :filter-option="filterOption" placeholder="选择参保城市" />
          </a-form-item></a-col>
          <a-col :span="12"><a-form-item label="部门（可选，留空=所有）">
            <a-input :value="socialOrgLabel" readonly placeholder="留空表示所有" style="width:calc(100% - 76px)" />
            <a-button style="margin-left:8px" @click="openSocialOrgPicker">选择</a-button>
            <a v-if="socialForm.orgCode" style="margin-left:8px" @click="clearSocialOrg">清除</a>
          </a-form-item></a-col>
        </a-row>
        <a-form-item label="社保/公积金申报基数"><a-input-number v-model:value="socialForm.base" :min="0" :precision="2" style="width:100%" /></a-form-item>
        <a-row :gutter="12">
          <a-col :span="8"><a-form-item label="养老个人比例"><a-input-number v-model:value="socialForm.pensionRate" :min="0" :max="1" :step="0.005" :precision="4" style="width:100%" /></a-form-item></a-col>
          <a-col :span="8"><a-form-item label="医疗个人比例"><a-input-number v-model:value="socialForm.medicalRate" :min="0" :max="1" :step="0.005" :precision="4" style="width:100%" /></a-form-item></a-col>
          <a-col :span="8"><a-form-item label="失业个人比例"><a-input-number v-model:value="socialForm.unemploymentRate" :min="0" :max="1" :step="0.005" :precision="4" style="width:100%" /></a-form-item></a-col>
          <a-col :span="8"><a-form-item label="工伤个人比例"><a-input-number v-model:value="socialForm.injuryRate" :min="0" :max="1" :step="0.005" :precision="4" style="width:100%" /></a-form-item></a-col>
          <a-col :span="8"><a-form-item label="生育个人比例"><a-input-number v-model:value="socialForm.maternityRate" :min="0" :max="1" :step="0.005" :precision="4" style="width:100%" /></a-form-item></a-col>
          <a-col :span="8"><a-form-item label="公积金个人比例"><a-input-number v-model:value="socialForm.housingRate" :min="0" :max="1" :step="0.005" :precision="4" style="width:100%" /></a-form-item></a-col>
        </a-row>
        <a-form-item label="备注"><a-textarea v-model:value="socialForm.remark" :rows="2" placeholder="选填" /></a-form-item>
      </a-form>
      <template #footer>
        <a-space><a-button @click="socialDrawer = false">取消</a-button>
          <a-button type="primary" :loading="saving" @click="saveSocial">保存</a-button></a-space>
      </template>
    </a-drawer>

    <!-- 社保配置：部门弹窗选择（点节点即回填） -->
    <a-modal v-model:open="socialOrgPickerOpen" title="选择部门" :width="480" :footer="null" centered>
      <a-input v-model:value="socialOrgKeyword" allow-clear placeholder="搜索部门名称 / 编码" style="margin-bottom:12px" />
      <div class="org-picker-tree">
        <a-tree :tree-data="socialOrgTreeData" :selected-keys="socialForm.orgCode ? [socialForm.orgCode] : []"
          :expanded-keys="socialOrgExpanded" block-node @expand="(keys: any) => (socialOrgExpanded = keys)"
          @select="onPickSocialOrg" />
      </div>
      <a-empty v-if="!socialOrgTreeData.length" description="未找到部门" />
    </a-modal>

    <!-- ============ 薪资异动编辑抽屉 ============ -->
    <a-drawer v-model:open="changeDrawer" :title="changeForm.id ? '编辑薪资异动' : '新增薪资异动'" :width="560" @close="changeDrawer = false">
      <a-form layout="vertical">
        <a-form-item label="员工">
          <a-select v-model:value="changeForm.employeeId" show-search :options="employeeOptions"
            :filter-option="filterOption" placeholder="选择员工" :disabled="!!changeForm.id"
            @change="onChangeChangeEmployee" />
        </a-form-item>
        <a-form-item label="部门">
          <a-input :value="changeForm.deptName" readonly placeholder="选择员工后自动带出" />
        </a-form-item>
        <a-row :gutter="12">
          <a-col :span="12"><a-form-item label="归属核算月份">
            <a-date-picker v-model:value="changeForm.period" picker="month" value-format="YYYY-MM"
              style="width:100%" placeholder="选择归属月份" :disabled-date="disableCalculatedPeriod" />
          </a-form-item></a-col>
          <a-col :span="12"><a-form-item label="异动类型">
            <a-select v-model:value="changeForm.type" :options="changeTypeOptions" placeholder="请选择" />
          </a-form-item></a-col>
        </a-row>
        <a-form-item label="事由">
          <a-input v-model:value="changeForm.reason" placeholder="如：Q3 优秀员工奖 / 上月薪资少发补发 / 上月多发扣回" />
        </a-form-item>
        <a-row :gutter="12">
          <a-col :span="12"><a-form-item label="金额（元，填正数）">
            <a-input-number v-model:value="changeForm.amount" :min="0" :precision="2" style="width:100%" />
          </a-form-item></a-col>
          <a-col :span="12"><a-form-item label="发生日期"><a-date-picker v-model:value="changeForm.occurrenceDate" value-format="YYYY-MM-DD" style="width:100%" /></a-form-item></a-col>
        </a-row>
        <a-form-item label="奖项/来源单号"><a-input v-model:value="changeForm.sourceNo" placeholder="选填" /></a-form-item>
        <a-form-item label="备注"><a-textarea v-model:value="changeForm.remark" :rows="2" placeholder="选填" /></a-form-item>
      </a-form>
      <template #footer>
        <a-space><a-button @click="changeDrawer = false">取消</a-button>
          <a-button type="primary" :loading="saving" @click="saveChange">保存</a-button></a-space>
      </template>
    </a-drawer>

    <!-- ============ 详情抽屉 ============ -->
    <a-drawer v-model:open="detailDrawer" title="薪资核算单详情" :width="900" @close="detailDrawer = false">
      <a-spin :spinning="detailLoading">
        <template v-if="detail">
          <a-descriptions :column="2" bordered size="small">
            <a-descriptions-item label="单号">{{ detail.no }}</a-descriptions-item>
            <a-descriptions-item label="核算月份">{{ detail.period }}</a-descriptions-item>
            <a-descriptions-item label="标题">{{ detail.title }}</a-descriptions-item>
            <a-descriptions-item label="状态"><a-tag :color="statusColor(detail.status)">{{ statusName(detail.status) }}</a-tag></a-descriptions-item>
            <a-descriptions-item label="人数">{{ detail.headCount }}</a-descriptions-item>
            <a-descriptions-item label="制单人">{{ detail.applicantName }}</a-descriptions-item>
            <a-descriptions-item label="应发合计">{{ money(detail.totalGross) }}</a-descriptions-item>
            <a-descriptions-item label="扣款合计">{{ money(detail.totalDeduct) }}</a-descriptions-item>
            <a-descriptions-item label="实发合计">{{ money(detail.totalNet) }}</a-descriptions-item>
            <a-descriptions-item label="财务状态">{{ detail.financeStatus }}</a-descriptions-item>
          </a-descriptions>
          <div v-if="detail.financeError" class="err-box">财务处理失败：{{ detail.financeError }}</div>
          <h4 class="sec-title">薪资明细</h4>
          <a-table :columns="detailItemColumns" :data-source="detail.items || []" row-key="id" size="small" :pagination="false">
            <template #bodyCell="{ column, record }">
              <template v-if="['attendanceDeduct','gross','social','tax','otherDeduct','net'].includes(column.key)">
                {{ money(record[column.key]) }}
              </template>
            </template>
          </a-table>
          <h4 class="sec-title">财务闭环</h4>
          <a-descriptions :column="2" bordered size="small">
            <a-descriptions-item label="应付单号">{{ detail.payableNo || '—' }}</a-descriptions-item>
            <a-descriptions-item label="付款单号">{{ detail.paymentNo || '—' }}</a-descriptions-item>
            <a-descriptions-item label="工资费用凭证">{{ detail.voucherNo || '—' }}</a-descriptions-item>
            <a-descriptions-item label="社保费用凭证">{{ detail.voucherSsNo || '—' }}</a-descriptions-item>
          </a-descriptions>
        </template>
      </a-spin>
    </a-drawer>

    <ApprovalDetailDrawer v-model:open="approvalOpen" :instance-id="approvalId" :biz-mode="true" />
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { message, Modal } from 'ant-design-vue'
import { PlusOutlined, ReloadOutlined, ImportOutlined } from '@ant-design/icons-vue'
import { useUserStore } from '@/stores/user'
import ApprovalDetailDrawer from '@/components/ApprovalDetailDrawer.vue'
import {
  pageArchives, saveArchive as apiSaveArchive, changeArchive as apiChangeArchive,
  submitArchive as apiSubmitArchive, withdrawArchive as apiWithdrawArchive, archiveApprovalInstance,
  sensitiveArchive as apiSensitiveArchive, employeeBankForArchive as apiEmployeeBank,
  pagePayrolls, payrollDetail, attendanceDraft as apiAttendanceDraft, usedPayrollPeriods, savePayroll as apiSavePayroll, submitPayroll as apiSubmit,
  withdrawPayroll as apiWithdraw, financeRetry as apiRetry, deletePayroll as apiDelete,
  pageSalaryChanges, saveSalaryChange as apiSaveChange, submitSalaryChange as apiSubmitChange,
  withdrawSalaryChange as apiWithdrawChange, salaryChangeApprovalInstance,
  voidSalaryChange as apiVoidChange, deleteSalaryChange as apiDeleteChange,
  pageSocialConfigs, saveSocialConfig as apiSaveSocial, deleteSocialConfig as apiDeleteSocial,
  updateSocialConfigStatus as apiSocialStatus,
  type Payroll, type SalaryArchive, type SalaryChange, type SocialConfig
} from '@/api/payroll'
import { pageEmployees, orgFlatten, orgTree, dictOptions, bizOptions } from '@/api/ehr'

const store = useUserStore()
const canArchive = computed(() => store.can('payroll:archive:manage'))
const canChange = computed(() => store.can('payroll:change:manage'))
const canSocial = computed(() => store.can('payroll:social:manage'))
const canCreate = computed(() => store.can('payroll:create'))
const canApprovalDetail = computed(() => store.can('payroll:approval-detail'))
const canSensitive = computed(() => store.can('payroll:salary:view') || store.can('employee:sensitive:view'))
const canArchiveSubmit = computed(() => store.can('payroll:submit'))
function approvalTagColor(st?: string) {
  return ({ DRAFT: 'default', APPROVING: 'processing', EFFECTIVE: 'success', REJECTED: 'error' } as Record<string, string>)[st || 'DRAFT'] || 'default'
}
const tab = ref(canArchive.value ? 'archive' : 'payroll')

const statusOptions = [
  { label: '草稿', value: 'DRAFT' }, { label: '审批中', value: 'APPROVING' },
  { label: '已驳回', value: 'REJECTED' }, { label: '财务处理中', value: 'FINANCE_PROCESSING' },
  { label: '财务失败', value: 'FINANCE_FAILED' }, { label: '已发放', value: 'PAID' }
]

function statusName(s: string) {
  return ({ DRAFT: '草稿', APPROVING: '审批中', REJECTED: '已驳回/撤回', FINANCE_PROCESSING: '财务处理中',
    FINANCE_FAILED: '财务失败', PAID: '已发放' } as Record<string, string>)[s] || s
}
function statusColor(s: string) {
  if (s === 'PAID') return 'green'
  if (s === 'APPROVING' || s === 'FINANCE_PROCESSING') return 'processing'
  if (s === 'REJECTED' || s === 'FINANCE_FAILED') return 'red'
  return 'default'
}
function money(v: unknown) {
  return Number(v || 0).toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
}
function filterOption(input: string, option: any) {
  return String(option?.label || '').toLowerCase().includes(input.toLowerCase())
}

/* ---------------- 员工选项 ---------------- */
const employeeOptions = ref<Array<{ label: string; value: string }>>([])
/** 员工 id → orgCode，用于选人后带出部门名（只读） */
const employeeOrgMap = ref<Record<string, string>>({})
async function loadEmployeeOptions() {
  try {
    const res = await pageEmployees({ page: 1, size: 500 })
    const list = res.list || []
    employeeOptions.value = list.map((e: any) => ({ label: `${e.name}（${e.empNo}）`, value: String(e.id) }))
    const map: Record<string, string> = {}
    list.forEach((e: any) => { map[String(e.id)] = String(e.orgCode || '') })
    employeeOrgMap.value = map
  } catch { /* ignore */ }
}

/* ---------------- 参保城市字典 / 组织选项（社保配置） ---------------- */
const cityOptions = ref<Array<{ label: string; value: string }>>([])
async function loadCityOptions() {
  try {
    const items = await dictOptions('ehr.job_city')
    cityOptions.value = (items || []).map((d) => ({ label: d.label || d.value, value: d.value }))
  } catch { cityOptions.value = [] }
}

/* 银行字典（biz_bank）：把工资卡里的银行编码翻译成中文行名 */
const bankOptions = ref<Array<{ label: string; value: string }>>([])
async function loadBankOptions() {
  try {
    const items = await bizOptions('bank')
    bankOptions.value = (items || []).map((d) => ({ label: d.label || d.value, value: d.value }))
  } catch { bankOptions.value = [] }
}
function bankLabel(code?: string) {
  if (!code) return ''
  return bankOptions.value.find((o) => o.value === code)?.label || code
}
/** 开户行展示：中文银行名 + 中文支行，再拼卡号；支行已含银行名则不重复 */
function bankDisplay(r: any) {
  const name = bankLabel(r.bankName)
  const branch = (r.bankBranch || '').trim()
  const head = branch
    ? (branch.startsWith(name) ? branch : (name ? `${name}${branch}` : branch))
    : (name || r.bankName || '')
  return head ? `${head} ${r.bankAccount || ''}`.trim() : (r.bankAccount || '')
}

const orgOptions = ref<Array<{ label: string; value: string }>>([])
async function loadOrgOptions() {
  try {
    const list = await orgFlatten() || []
    orgOptions.value = list.map((o: any) => ({ label: o.name || o.title || o.code, value: String(o.code || o.id) }))
  } catch { /* ignore */ }
}
/** 组织编码 → 部门名称；未命中时回退编码 */
function orgNameByCode(code?: string) {
  if (!code) return ''
  return orgOptions.value.find((o) => o.value === String(code))?.label || String(code)
}

/* ---------------- 薪资档案 ---------------- */
const archiveKeyword = ref('')
const archiveRows = ref<SalaryArchive[]>([])
const archiveLoading = ref(false)
const archivePage = ref(1), archiveSize = ref(20), archiveTotal = ref(0)
const archivePagination = computed(() => ({
  current: archivePage.value, pageSize: archiveSize.value, total: archiveTotal.value,
  showSizeChanger: true, showTotal: (t: number) => `共 ${t} 条`
}))
const archiveColumns = [
  { title: '工号', dataIndex: 'empNo', key: 'empNo', width: 90 },
  { title: '姓名', dataIndex: 'name', key: 'name', width: 100 },
  { title: '部门', dataIndex: 'orgCode', key: 'department', width: 180 },
  { title: '基本/岗位/补贴/绩效/工龄', key: 'salary' },
  { title: '工资卡', key: 'bank' }, { title: '状态', key: 'status', width: 80 },
  { title: '审批状态', key: 'approvalStatus', width: 90 },
  { title: '操作', key: 'action', width: 320 }
]
const archiveDrawer = ref(false)
const archiveForm = reactive<any>({})
/** 查看档案抽屉：明文走 sensitiveArchive（含权限+审计），部门编码映射中文 */
const archiveViewDrawer = ref(false)
const archiveViewLoading = ref(false)
const archiveViewData = ref<SalaryArchive | null>(null)
async function openArchiveView(record: SalaryArchive) {
  archiveViewDrawer.value = true
  archiveViewLoading.value = true
  archiveViewData.value = null
  try {
    const plain = await apiSensitiveArchive(record.id)
    archiveViewData.value = { ...plain, orgName: orgNameByCode(plain.orgCode || record.orgCode) } as any
  } catch (e: any) {
    message.error(e?.message || '无查看薪资明细权限')
  } finally {
    archiveViewLoading.value = false
  }
}
/** 已点「查看薪资」的档案明文（按 id 缓存，仅前端态，不落库） */
const archivePlain = reactive<Record<string, SalaryArchive>>({})
function plainSalary(record: any): SalaryArchive {
  return archivePlain[record.id] || record
}
async function revealArchive(record: any) {
  if (archivePlain[record.id]) { delete archivePlain[record.id]; return }
  try {
    archivePlain[record.id] = await apiSensitiveArchive(record.id)
  } catch (e: any) {
    message.error(e?.message || '无查看薪资明细权限')
  }
}
async function onArchiveEmployeeChange(employeeId: string) {
  if (!employeeId || archiveForm.id) return
  try {
    const bank = await apiEmployeeBank(employeeId)
    archiveForm.bankAccount = bank?.bankAccount || ''
    archiveForm.bankName = bank?.bankName || ''
  } catch { /* 带出失败不阻断手工录入 */ }
}

async function reloadArchive() {
  archiveLoading.value = true
  try {
    const res = await pageArchives({ keyword: archiveKeyword.value, page: archivePage.value, size: archiveSize.value })
    archiveRows.value = res.list || []; archiveTotal.value = res.total || 0
  } finally { archiveLoading.value = false }
}
function onArchiveChange(p: any) { archivePage.value = p.current || 1; archiveSize.value = p.pageSize || 20; reloadArchive() }
/** true=发起变更（写待生效快照走审批）；false=新建/草稿编辑 */
const archiveChangeMode = ref(false)
async function openArchive(record?: any, changeMode = false) {
  archiveChangeMode.value = changeMode
  archiveForm.id = record?.id || ''
  archiveForm.employeeId = record?.employeeId || undefined
  archiveForm.changeRemark = ''
  // 列表五项默认打码：编辑前须经受审计接口取明文，禁止把掩码值回填或提交
  let source: any = record
  if (record?.salaryMasked) {
    try {
      source = await apiSensitiveArchive(record.id)
    } catch (e: any) {
      message.error(e?.message || '无查看薪资明细权限，无法编辑该档案')
      return
    }
  }
  archiveForm.baseSalary = source?.baseSalary ?? 0
  archiveForm.positionSalary = source?.positionSalary ?? 0
  archiveForm.allowance = source?.allowance ?? 0
  archiveForm.performanceSalary = source?.performanceSalary ?? 0
  archiveForm.senioritySalary = source?.senioritySalary ?? 0
  archiveForm.effectiveFrom = source?.effectiveFrom || undefined
  archiveForm.bankAccount = source?.bankAccount || ''
  archiveForm.bankName = source?.bankName || ''
  archiveForm.bankBranch = source?.bankBranch || ''
  archiveDrawer.value = true
}
const saving = ref(false)
/** submitAfter=true：保存后立即提交审批；变更模式固定走审批 */
async function saveArchive(submitAfter = false) {
  if (!archiveForm.employeeId) { message.warning('请选择员工'); return }
  if (archiveChangeMode.value && !String(archiveForm.changeRemark || '').trim()) {
    message.warning('请填写变更事由'); return
  }
  saving.value = true
  try {
    const saved = archiveChangeMode.value
      ? await apiChangeArchive(String(archiveForm.id), { ...archiveForm })
      : await apiSaveArchive({ ...archiveForm })
    if (archiveChangeMode.value || submitAfter) {
      const id = String(saved?.id || archiveForm.id)
      await apiSubmitArchive(id)
      message.success(archiveChangeMode.value ? '变更已提交审批，待部门主管与HR负责人审批' : '已保存并提交审批')
    } else {
      message.success('已保存草稿')
    }
    archiveDrawer.value = false
    reloadArchive()
  } finally { saving.value = false }
}
function submitArchive(record: SalaryArchive) {
  Modal.confirm({
    title: '提交审批',
    content: `确认提交「${record.name} · ${record.empNo}」的薪资档案？审批通过后将锁定，后续调整须走变更。`,
    onOk: async () => { await apiSubmitArchive(record.id); message.success('已提交审批'); reloadArchive() }
  })
}
function withdrawArchive(record: SalaryArchive) {
  Modal.confirm({
    title: '撤回审批', content: `确认撤回「${record.name}」的薪资档案审批？`,
    onOk: async () => { await apiWithdrawArchive(record.id); message.success('已撤回'); reloadArchive() }
  })
}
async function openArchiveApproval(record: SalaryArchive) {
  const instanceId = await archiveApprovalInstance(record.id)
  if (!instanceId) { message.warning('该档案暂无审批记录'); return }
  approvalId.value = instanceId
  approvalOpen.value = true
}

/* ---------------- 社保配置 ---------------- */
const socialKeyword = ref(''), socialStatus = ref<string | undefined>(undefined)
const socialRows = ref<SocialConfig[]>([]), socialLoading = ref(false)
const socialPage = ref(1), socialSize = ref(20), socialTotal = ref(0)
const socialPagination = computed(() => ({
  current: socialPage.value, pageSize: socialSize.value, total: socialTotal.value,
  showSizeChanger: true, showTotal: (t: number) => `共 ${t} 条`
}))
const socialStatusOptions = [{ label: '启用', value: 'ACTIVE' }, { label: '停用', value: 'INACTIVE' }]
const socialColumns = [
  { title: '参保城市', dataIndex: 'city', key: 'city', width: 120 },
  { title: '部门', dataIndex: 'orgCode', key: 'scope', width: 220 },
  { title: '申报基数', dataIndex: 'base', key: 'base', width: 120 },
  { title: '个人合计比例', dataIndex: 'totalRate', key: 'rates', width: 130 },
  { title: '个人扣款合计', dataIndex: 'socialAmount', key: 'socialAmount', width: 140 },
  { title: '分项', dataIndex: 'socialDetail', key: 'socialDetail' },
  { title: '状态', dataIndex: 'status', key: 'status', width: 90 },
  { title: '操作', key: 'action', width: 120 }
]
async function reloadSocial() {
  if (!canSocial.value) return
  socialLoading.value = true
  try {
    const res = await pageSocialConfigs({ keyword: socialKeyword.value, status: socialStatus.value,
      page: socialPage.value, size: socialSize.value })
    socialRows.value = res.list || []; socialTotal.value = res.total || 0
  } finally { socialLoading.value = false }
}
function onSocialTable(p: any) { socialPage.value = p.current || 1; socialSize.value = p.pageSize || 20; reloadSocial() }
const socialDrawer = ref(false)
const socialForm = reactive<any>({})
function openSocial(record?: any) {
  socialForm.id = record?.id || ''
  socialForm.city = record?.city || ''
  socialForm.orgCode = record?.orgCode || undefined
  socialForm.base = record?.base ?? 0
  socialForm.pensionRate = record?.pensionRate ?? 0
  socialForm.medicalRate = record?.medicalRate ?? 0
  socialForm.unemploymentRate = record?.unemploymentRate ?? 0
  socialForm.injuryRate = record?.injuryRate ?? 0
  socialForm.maternityRate = record?.maternityRate ?? 0
  socialForm.housingRate = record?.housingRate ?? 0
  socialForm.remark = record?.remark || ''
  socialForm.orgName = record?.orgName || ''
  socialDrawer.value = true
}

/* ---------------- 社保配置：部门弹窗树选择 ---------------- */
const socialOrgPickerOpen = ref(false)
const socialOrgKeyword = ref('')
const socialOrgRaw = ref<any[]>([])
const socialOrgExpanded = ref<string[]>([])
const socialOrgLabel = computed(() =>
  orgOptions.value.find((o) => o.value === socialForm.orgCode)?.label || socialForm.orgName || '')
const socialOrgTreeData = computed(() => {
  const kw = socialOrgKeyword.value.trim().toLowerCase()
  const build = (nodes: any[]): any[] => {
    const result: any[] = []
    for (const n of nodes || []) {
      const children = n.children?.length ? build(n.children) : []
      const selfHit = !kw || String(n.name || '').toLowerCase().includes(kw)
        || String(n.code || '').toLowerCase().includes(kw)
      if (!selfHit && !children.length) continue
      const key = String(n.code || n.id)
      result.push({
        key,
        title: `${n.name || n.shortName || key}${n.code ? `（${n.code}）` : ''}`,
        children: children.length ? children : undefined
      })
    }
    return result
  }
  return build(socialOrgRaw.value)
})
async function openSocialOrgPicker() {
  socialOrgKeyword.value = ''
  try {
    socialOrgRaw.value = (await orgTree()) || []
  } catch {
    socialOrgRaw.value = []
  }
  const keys: string[] = []
  const walk = (nodes: any[]) => nodes.forEach((n) => {
    keys.push(String(n.code || n.id))
    if (n.children?.length) walk(n.children)
  })
  walk(socialOrgRaw.value)
  socialOrgExpanded.value = keys
  socialOrgPickerOpen.value = true
}
function onPickSocialOrg(_keys: any[], info: any) {
  if (!info?.selected) return
  const code = String(info.node?.code || info.node?.key || '')
  socialForm.orgCode = code || undefined
  socialForm.orgName = String(info.node?.title || info.node?.name || '')
  socialOrgPickerOpen.value = false
}
function clearSocialOrg() {
  socialForm.orgCode = undefined
  socialForm.orgName = ''
}

async function saveSocial() {
  if (!socialForm.city || !String(socialForm.city).trim()) { message.warning('参保城市必填'); return }
  if (!socialForm.base || Number(socialForm.base) < 0) { message.warning('请填写社保基数'); return }
  const org = orgOptions.value.find((o) => o.value === socialForm.orgCode)
  saving.value = true
  try {
    await apiSaveSocial({ ...socialForm, orgName: org?.label || socialForm.orgName || '' })
    message.success('已保存'); socialDrawer.value = false; reloadSocial()
  } finally { saving.value = false }
}
async function toggleSocialStatus(record: SocialConfig) {
  const next = record.status === 'ACTIVE' ? 'INACTIVE' : 'ACTIVE'
  try {
    await apiSocialStatus(record.id, next)
    message.success(next === 'ACTIVE' ? '已启用' : '已停用'); reloadSocial()
  } catch { /* 拦截器已提示 */ }
}
function removeSocial(record: SocialConfig) {
  Modal.confirm({ title: '确认删除', content: `删除 ${record.city} 的社保配置？`, onOk: async () => {
    await apiDeleteSocial(record.id); message.success('已删除'); reloadSocial()
  }})
}

/* ---------------- 薪资异动 ---------------- */
const changeKeyword = ref(''), changePeriod = ref(''), changeStatus = ref<string | undefined>(undefined)
const changeRows = ref<SalaryChange[]>([]), changeLoading = ref(false)
const changePage = ref(1), changeSize = ref(20), changeTotal = ref(0)
const changePagination = computed(() => ({
  current: changePage.value, pageSize: changeSize.value, total: changeTotal.value,
  showSizeChanger: true, showTotal: (t: number) => `共 ${t} 条`
}))
const changeTypeOptions = [
  { label: '奖金', value: 'BONUS' }, { label: '奖项奖金', value: 'AWARD' },
  { label: '补发（上月少发）', value: 'REISSUE' }, { label: '扣回（上月多发）', value: 'DEDUCT' }
]
const changeStatusOptions = [
  { label: '草稿', value: 'DRAFT' }, { label: '审批中', value: 'APPROVING' },
  { label: '已生效', value: 'ACTIVE' }, { label: '已驳回', value: 'REJECTED' },
  { label: '已并入', value: 'APPLIED' }, { label: '已作废', value: 'VOID' }
]
const changeColumns = [
  { title: '工号', key: 'empNo', width: 90 }, { title: '姓名', key: 'name', width: 90 },
  { title: '归属月份', key: 'period', width: 100 }, { title: '类型', key: 'typeName', width: 140 },
  { title: '事由', key: 'reason' }, { title: '金额', key: 'amount', width: 120 },
  { title: '状态', key: 'status', width: 110 }, { title: '录入人', key: 'applicantName', width: 90 },
  { title: '操作', key: 'action', width: 280 }
]
function changeStatusName(s: string) {
  return ({ DRAFT: '草稿', APPROVING: '审批中', ACTIVE: '已生效', REJECTED: '已驳回',
    APPLIED: '已并入', VOID: '已作废' } as Record<string, string>)[s] || s
}
function changeStatusColor(s: string) {
  return ({ DRAFT: 'default', APPROVING: 'processing', ACTIVE: 'green', REJECTED: 'error',
    APPLIED: 'success', VOID: 'default' } as Record<string, string>)[s] || 'default'
}
async function reloadChanges() {
  if (!canChange.value) return
  changeLoading.value = true
  try {
    const res = await pageSalaryChanges({ keyword: changeKeyword.value, period: changePeriod.value,
      status: changeStatus.value, page: changePage.value, size: changeSize.value })
    changeRows.value = res.list || []; changeTotal.value = res.total || 0
  } finally { changeLoading.value = false }
}
function onChangeTable(p: any) { changePage.value = p.current || 1; changeSize.value = p.pageSize || 20; reloadChanges() }
const changeDrawer = ref(false)
const changeForm = reactive<any>({})
/** 已生成核算单的月份，禁止选为薪资异动归属月份 */
const calculatedPeriods = ref<string[]>([])
async function loadCalculatedPeriods() {
  try { calculatedPeriods.value = await usedPayrollPeriods() } catch { calculatedPeriods.value = [] }
}
function disableCalculatedPeriod(date: any) {
  return calculatedPeriods.value.includes(date?.format?.('YYYY-MM'))
}
/** 新建时默认取当前月；若已核算则顺延到下一个未核算月份 */
function firstAvailablePeriod() {
  const now = new Date()
  let y = now.getFullYear(), m = now.getMonth() + 1
  for (let i = 0; i < 24; i++) {
    const p = `${y}-${String(m).padStart(2, '0')}`
    if (!calculatedPeriods.value.includes(p)) return p
    m += 1
    if (m > 12) { m = 1; y += 1 }
  }
  return `${y}-${String(m).padStart(2, '0')}`
}
/** 选员工后带出部门名（只读展示，orgCode 由后端保存时从员工档案写入） */
function onChangeChangeEmployee(employeeId: string) {
  changeForm.deptName = orgNameByCode(employeeOrgMap.value[String(employeeId)])
}
async function openChange(record?: any) {
  await loadCalculatedPeriods()
  changeForm.id = record?.id || ''
  changeForm.employeeId = record?.employeeId || undefined
  // 编辑时从单据 orgCode 回填部门；新建留空，选人后由 onChangeChangeEmployee 带出
  changeForm.deptName = orgNameByCode(record?.orgCode || employeeOrgMap.value[String(record?.employeeId || '')])
  changeForm.period = record?.period || firstAvailablePeriod()
  changeForm.type = record?.type || 'BONUS'
  changeForm.reason = record?.reason || ''
  changeForm.amount = record?.amount ?? 0
  changeForm.sourceNo = record?.sourceNo || ''
  changeForm.occurrenceDate = record?.occurrenceDate || undefined
  changeForm.remark = record?.remark || ''
  changeDrawer.value = true
}
async function saveChange() {
  if (!changeForm.employeeId) { message.warning('请选择员工'); return }
  if (!/^\d{4}-\d{2}$/.test(changeForm.period || '')) { message.warning('请选择归属核算月份'); return }
  if (!changeForm.id && calculatedPeriods.value.includes(changeForm.period)) {
    message.warning('该归属月份已进行薪资核算，请重新选择'); return
  }
  if (!changeForm.reason || !String(changeForm.reason).trim()) { message.warning('请填写事由'); return }
  if (!changeForm.amount || Number(changeForm.amount) <= 0) { message.warning('金额必须大于 0'); return }
  saving.value = true
  try {
    // deptName 仅前端只读展示，orgCode 由后端按 employeeId 从员工档案写入
    const { deptName: _deptName, ...payload } = changeForm
    await apiSaveChange(payload); message.success('已保存草稿，请提交审批'); changeDrawer.value = false; reloadChanges()
  } finally { saving.value = false }
}
function submitChange(record: SalaryChange) {
  Modal.confirm({ title: '提交审批', content: `确认提交「${record.name} · ${record.reason}」？审批通过后才可并入薪资核算。`, onOk: async () => {
    await apiSubmitChange(record.id); message.success('已提交审批'); reloadChanges()
  }})
}
function withdrawChange(record: SalaryChange) {
  Modal.confirm({ title: '撤回审批', content: `确认撤回「${record.name} · ${record.reason}」？`, onOk: async () => {
    await apiWithdrawChange(record.id); message.success('已撤回'); reloadChanges()
  }})
}
async function openChangeApproval(record: SalaryChange) {
  const instanceId = await salaryChangeApprovalInstance(record.id)
  if (!instanceId) { message.warning('该异动暂无审批记录'); return }
  approvalId.value = instanceId; approvalOpen.value = true
}
function voidChange(record: SalaryChange) {
  Modal.confirm({ title: '作废异动', content: `确认作废「${record.name} · ${record.reason}」？`, onOk: async () => {
    await apiVoidChange(record.id); message.success('已作废'); reloadChanges()
  }})
}
function removeChange(record: SalaryChange) {
  Modal.confirm({ title: '确认删除', content: `删除「${record.name} · ${record.reason}」？`, onOk: async () => {
    await apiDeleteChange(record.id); message.success('已删除'); reloadChanges()
  }})
}

/* ---------------- 薪资核算 ---------------- */
const keyword = ref(''), period = ref(''), status = ref<string | undefined>(undefined)
const rows = ref<Payroll[]>([]), loading = ref(false)
const page = ref(1), size = ref(20), total = ref(0)
const pagination = computed(() => ({
  current: page.value, pageSize: size.value, total: total.value,
  showSizeChanger: true, showTotal: (t: number) => `共 ${t} 条`
}))
const payrollColumns = [
  { title: '单号', key: 'no', width: 170 }, { title: '核算月份', key: 'period', width: 110 },
  { title: '标题', key: 'title' }, { title: '人数', key: 'headCount', width: 70 },
  { title: '应发合计', key: 'totalGross', width: 120 }, { title: '实发合计', key: 'totalNet', width: 120 },
  { title: '状态', key: 'status', width: 120 }, { title: '财务', key: 'finance', width: 100 },
  { title: '操作', key: 'action', width: 300 }
]

async function reload() {
  loading.value = true
  try {
    const res = await pagePayrolls({ keyword: keyword.value, period: period.value, status: status.value, page: page.value, size: size.value })
    rows.value = res.list || []; total.value = res.total || 0
  } finally { loading.value = false }
}
function onTableChange(p: any) { page.value = p.current || 1; size.value = p.pageSize || 20; reload() }

/** 核算月份次月 10 号及之后才允许生成/编辑/提交（与服务端 assertPeriodOperable 同口径） */
function periodOperable(p: string) {
  if (!/^\d{4}-\d{2}$/.test(p || '')) return false
  const [y, m] = p.split('-').map(Number)
  const open = new Date(y, m, 10) // m 为 1~12，JS 月份 0 起，正好落在次月
  const today = new Date()
  today.setHours(0, 0, 0, 0)
  return today >= open
}
const previousPeriod = computed(() => {
  const d = new Date()
  const y = d.getMonth() === 0 ? d.getFullYear() - 1 : d.getFullYear()
  const m = d.getMonth() === 0 ? 12 : d.getMonth()
  return `${y}-${String(m).padStart(2, '0')}`
})
const form = reactive<any>({ id: '', period: '', title: '', items: [] })
const formDrawer = ref(false)
const itemColumns = [
  { title: '员工', key: 'employee', width: 160 },
  { title: '基本', key: 'base', width: 92 }, { title: '岗位', key: 'position', width: 92 },
  { title: '补贴', key: 'allowance', width: 92 }, { title: '绩效', key: 'performance', width: 92 },
  { title: '工龄', key: 'seniority', width: 92 },
  { title: '奖金/补发', key: 'bonus', width: 100 }, { title: '调整', key: 'adjustment', width: 90 },
  { title: '异动事由', key: 'changeRemark', width: 160 },
  { title: '实出勤/应出勤 · 缺勤分钟', key: 'attendance', width: 190 },
  { title: '考勤扣款', key: 'attendanceDeduct', width: 110 },
  { title: '应发', key: 'gross', width: 100 },
  { title: '社保', key: 'social', width: 92 }, { title: '个税', key: 'tax', width: 92 },
  { title: '社保分项', key: 'socialDetail', width: 160 },
  { title: '其他扣款', key: 'otherDeduct', width: 100 }, { title: '实发', key: 'net', width: 100 },
  { title: '操作', key: 'action', width: 100, fixed: 'right' }
]
function blankItem(): any {
  return { rowKey: String(Date.now()) + Math.random(), employeeId: undefined, empNo: '', name: '',
    base: 0, position: 0, allowance: 0, performance: 0, seniority: 0,
    bonus: null, adjustment: null, changeRemark: '',
    social: null, socialDetail: '', tax: null, otherDeduct: 0, attendanceDeduct: 0,
    shouldDays: 0, actualDays: 0, leaveDays: 0, absentDays: 0, absentMinutes: 0,
    lateMinutes: 0, overtimeHours: 0, attendanceConfirmed: 0, gross: 0, net: 0 }
}
async function openPayroll(record?: any) {
  form.id = record?.id || ''
  form.period = record?.period || previousPeriod.value
  form.title = record?.title || ''
  form.items = record
    ? (record.items || []).map((it: any) => ({ ...it, rowKey: String(it.id) }))
    : [blankItem()]
  formDrawer.value = true
}
/**
 * 从薪资档案带入：一次性生成完整核算明细——五项固定工资 + 当月考勤缺勤扣款 +
 * 已生效薪资异动金额 + 社保 + 个税 + 应发/实发，全部由后端按核算月份测算，前端仅展示与手工微调。
 */
async function fillFromArchive() {
  if (!form.period || !/^\d{4}-\d{2}$/.test(form.period)) { message.warning('请先填写核算月份 yyyy-MM'); return }
  if (!periodOperable(form.period)) { message.warning('仅支持次月 10 号及之后生成上个月核算单'); return }
  try {
    const draft = await apiAttendanceDraft(form.period)
    form.title = draft?.title || form.title
    form.items = (draft?.items || []).map((it: any, i: number) => ({
      ...it, rowKey: String(it.employeeId || i), id: undefined
    }))
    if (draft?.attendanceWarning) message.warning(draft.attendanceWarning)
    else message.success(`已带入 ${form.items.length} 人完整核算数据`)
  } catch (e: any) {
    message.error(e?.message || '带入失败，请检查当月考勤与薪资档案')
  }
}
function removeItem(index: number) { form.items.splice(index, 1) }
function onItemEmployee(record: any) {
  const opt = employeeOptions.value.find(o => o.value === record.employeeId)
  if (opt) { const m = String(opt.label).match(/^(.*)（(.*)）$/); if (m) { record.name = m[1]; record.empNo = m[2] } }
}
function recalc(record: any) {
  const gross = Number(record.base||0) + Number(record.position||0) + Number(record.allowance||0)
    + Number(record.performance||0) + Number(record.seniority||0)
    + Number(record.bonus||0) + Number(record.adjustment||0)
  record.gross = Number(gross.toFixed(2))
  record.net = Number((gross - (Number(record.social||0) + Number(record.tax||0)
    + Number(record.otherDeduct||0) + Number(record.attendanceDeduct||0))).toFixed(2))
}
const totals = computed(() => form.items.reduce((acc: any, it: any) => {
  acc.gross += Number(it.gross||0)
  acc.deduct += Number(it.social||0)+Number(it.tax||0)+Number(it.otherDeduct||0)+Number(it.attendanceDeduct||0)
  acc.net += Number(it.net||0)
  return acc
}, { gross: 0, deduct: 0, net: 0 }))

async function savePayroll() {
  if (!form.period || !/^\d{4}-\d{2}$/.test(form.period)) { message.warning('请填写核算月份 yyyy-MM'); return }
  if (!periodOperable(form.period)) { message.warning('仅支持次月 10 号及之后保存上个月核算单'); return }
  if (!form.items.length || form.items.some((i: any) => !i.employeeId)) { message.warning('请为每行选择员工'); return }
  saving.value = true
  try {
    await apiSavePayroll({
      id: form.id || undefined, period: form.period, title: form.title,
      items: form.items.map((i: any) => ({
        id: i.id || undefined, employeeId: i.employeeId, empNo: i.empNo, name: i.name, orgCode: i.orgCode,
        base: i.base, position: i.position, allowance: i.allowance, performance: i.performance, seniority: i.seniority,
        bonus: i.bonus, adjustment: i.adjustment, changeRemark: i.changeRemark,
        gross: i.gross, social: i.social, socialDetail: i.socialDetail, tax: i.tax,
        otherDeduct: i.otherDeduct, attendanceDeduct: i.attendanceDeduct,
        shouldDays: i.shouldDays, actualDays: i.actualDays, leaveDays: i.leaveDays,
        absentDays: i.absentDays, absentMinutes: i.absentMinutes, lateMinutes: i.lateMinutes,
        overtimeHours: i.overtimeHours, attendanceConfirmed: i.attendanceConfirmed,
        net: i.net, bankAccount: i.bankAccount, bankName: i.bankName
      }))
    })
    message.success('已保存'); formDrawer.value = false; reload()
  } finally { saving.value = false }
}
async function submit(record: Payroll) {
  if (!periodOperable(record.period)) { message.warning('仅支持次月 10 号及之后提交上个月核算单'); return }
  await apiSubmit(record.id); message.success('已提交审批'); reload()
}
function withdraw(record: Payroll) {
  Modal.confirm({ title: '撤回审批', content: `确认撤回 ${record.no}？`, onOk: async () => { await apiWithdraw(record.id); message.success('已撤回'); reload() } })
}
function removePayroll(record: Payroll) {
  Modal.confirm({ title: '确认删除', content: `删除 ${record.no}？`, onOk: async () => { await apiDelete(record.id); message.success('已删除'); reload() } })
}
async function retry(record: Payroll) { await apiRetry(record.id); message.success('已重新触发财务处理'); reload() }

const detailDrawer = ref(false), detailLoading = ref(false), detail = ref<Payroll | null>(null)
const detailItemColumns = [
  { title: '工号', key: 'empNo', width: 90 }, { title: '姓名', key: 'name', width: 90 },
  { title: '奖金/补发', key: 'bonus', width: 100 }, { title: '调整', key: 'adjustment', width: 90 },
  { title: '异动事由', key: 'changeRemark', width: 180 },
  { title: '考勤扣款', key: 'attendanceDeduct', width: 110 },
  { title: '应发', key: 'gross', width: 110 }, { title: '社保', key: 'social', width: 90 },
  { title: '个税', key: 'tax', width: 90 }, { title: '其他', key: 'otherDeduct', width: 90 },
  { title: '实发', key: 'net', width: 110 }, { title: '发放状态', key: 'paymentStatus', width: 100 }
]
async function openDetail(record: Payroll) {
  detailDrawer.value = true; detailLoading.value = true
  try { detail.value = await payrollDetail(record.id) } finally { detailLoading.value = false }
}

const approvalOpen = ref(false), approvalId = ref<string | null>(null)
function openApproval(record: Payroll) { approvalId.value = record.approvalInstanceId; approvalOpen.value = true }

async function openFromLink() {
  // 薪资档案业务待办：?tab=archive&archiveId=xxx 切到档案页并按档案ID定位
  const archiveId = String(route.query.archiveId || '')
  if (archiveId && canArchive.value) {
    tab.value = 'archive'; archiveKeyword.value = ''
    await reloadArchive()
    const hit = archiveRows.value.find((r) => String(r.id) === archiveId)
    if (hit) archiveKeyword.value = hit.name || hit.empNo || ''
    return
  }
  // 薪资异动业务待办：?tab=change&changeId=xxx 直接切到异动页并打开对应单据
  const changeId = String(route.query.changeId || '')
  if (changeId && canChange.value) {
    tab.value = 'change'
    await reloadChanges()
    const hit = changeRows.value.find((r) => String(r.id) === changeId)
    if (hit) openChange(hit)
    return
  }
  const no = String(route.query.no || '')
  if (!no) return
  tab.value = 'payroll'; period.value = ''; keyword.value = no
  await reload()
  const hit = rows.value.find((r) => r.no === no)
  if (hit) await openDetail(hit)
}

const route = useRoute()
onMounted(() => {
  if (canArchive.value) { reloadArchive(); loadBankOptions(); loadOrgOptions() }
  if (canChange.value) { reloadChanges(); loadOrgOptions() }
  if (canSocial.value) { reloadSocial(); loadOrgOptions(); loadCityOptions() }
  reload(); loadEmployeeOptions(); openFromLink()
})
</script>

<style scoped>
.page-root { display: flex; flex-direction: column; height: 100%; }
.att-head { flex: none; }
.toolbar { display: flex; justify-content: space-between; align-items: center; padding: 8px 0; gap: 12px; }
.toolbar-left, .toolbar-right { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.panel { background: #fff; border-radius: 6px; }
.panel-body { padding: 4px 8px; }
.ft-grow { flex: 1; min-height: 0; }
.ft-scroll { overflow: auto; }
.items-head { display: flex; justify-content: space-between; align-items: center; margin: 12px 0 8px; font-weight: 600; }
.totals { display: flex; gap: 24px; margin-top: 12px; padding: 10px; background: #f5f5f5; border-radius: 4px; }
.sec-title { margin: 16px 0 8px; font-size: 14px; }
.err-box { color: #ff4d4f; background: #fff2f0; padding: 8px 12px; border-radius: 4px; margin-top: 12px; }
.tip-box { color: #666; background: #f5f5f5; padding: 8px 12px; border-radius: 4px; font-size: 12px; }
.cell-ellipsis { display: inline-block; max-width: 150px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; vertical-align: bottom; }
.muted { color: #999; font-size: 12px; }
.org-picker-tree { max-height: 360px; overflow: auto; border: 1px solid #f0f0f0; border-radius: 4px; padding: 8px; }
</style>
