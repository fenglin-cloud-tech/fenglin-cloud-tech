<script setup>
import { computed, reactive, ref, watch } from 'vue'
import OrgTreeNode from './OrgTreeNode.vue'
import StatusState from './StatusState.vue'

const props = defineProps({
  tree: { type: Array, default: () => [] },
  totals: { type: Object, default: null },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  selectedId: { type: String, default: '' },
  canOrgWrite: { type: Boolean, default: false },
  canEmployeeWrite: { type: Boolean, default: false },
  saveDepartment: { type: Function, default: null },
  savePosition: { type: Function, default: null }
})

const emit = defineEmits(['retry', 'select', 'saved', 'onboard'])

const keyword = ref('')
const expandedIds = ref([])

const deptDialog = reactive({
  open: false,
  mode: 'create',
  id: '',
  saving: false,
  error: '',
  form: { name: '', code: '', parentId: '', leader: '', establishment: 1, location: '' }
})

const posDialog = reactive({
  open: false,
  id: '',
  saving: false,
  error: '',
  form: { name: '', departmentId: '', level: '', code: '', establishment: 1 }
})

function collectIds(nodes, depth = 0, target = []) {
  nodes.forEach(node => {
    if (depth <= 1) {
      target.push(node.id)
    }
    collectIds(node.children || [], depth + 1, target)
  })
  return target
}

watch(
  () => props.tree,
  nodes => {
    if (nodes.length && !expandedIds.value.length) {
      expandedIds.value = collectIds(nodes)
    }
  },
  { immediate: true }
)

function filterTree(nodes, text) {
  if (!text) {
    return nodes
  }
  const result = []
  nodes.forEach(node => {
    const children = filterTree(node.children || [], text)
    const hit = `${node.name} ${node.code} ${node.leader || ''}`.toLowerCase().includes(text)
    if (hit || children.length) {
      result.push({ ...node, children })
    }
  })
  return result
}

const filteredTree = computed(() => filterTree(props.tree, keyword.value.trim().toLowerCase()))

function allIds(nodes, target = []) {
  nodes.forEach(node => {
    target.push(node.id)
    allIds(node.children || [], target)
  })
  return target
}

const effectiveExpanded = computed(() =>
  keyword.value.trim() ? allIds(filteredTree.value) : expandedIds.value
)

function toggle(id) {
  const set = new Set(expandedIds.value)
  if (set.has(id)) {
    set.delete(id)
  } else {
    set.add(id)
  }
  expandedIds.value = [...set]
}

function findNode(nodes, id) {
  for (const node of nodes) {
    if (node.id === id) {
      return node
    }
    const hit = findNode(node.children || [], id)
    if (hit) {
      return hit
    }
  }
  return null
}

const selected = computed(() => findNode(props.tree, props.selectedId) || props.tree[0] || null)

const usage = computed(() => {
  if (!selected.value?.establishment) {
    return 0
  }
  return Math.min(100, Math.round((selected.value.headcount / selected.value.establishment) * 100))
})

const flatDepartments = computed(() => {
  const result = []
  function walk(nodes, depth) {
    nodes.forEach(node => {
      result.push({ id: node.id, name: node.name, depth })
      walk(node.children || [], depth + 1)
    })
  }
  walk(props.tree, 0)
  return result
})

function openDeptDialog(mode, node) {
  deptDialog.mode = mode
  deptDialog.error = ''
  deptDialog.saving = false
  if (mode === 'edit' && node) {
    deptDialog.id = node.id
    deptDialog.form = {
      name: node.name,
      code: node.code,
      parentId: '',
      leader: node.leader || '',
      establishment: node.establishment,
      location: node.location || ''
    }
  } else {
    deptDialog.id = ''
    deptDialog.form = {
      name: '',
      code: '',
      parentId: selected.value?.id || '',
      leader: '',
      establishment: 1,
      location: selected.value?.location || ''
    }
  }
  deptDialog.open = true
}

async function submitDepartment() {
  if (!deptDialog.form.name.trim()) {
    deptDialog.error = '请输入部门名称'
    return
  }
  if (!deptDialog.form.code.trim()) {
    deptDialog.error = '请输入部门编码'
    return
  }
  if (Number(deptDialog.form.establishment) < 0) {
    deptDialog.error = '编制人数不能为负数'
    return
  }
  if (!props.saveDepartment) {
    return
  }
  deptDialog.saving = true
  deptDialog.error = ''
  try {
    const payload = {
      name: deptDialog.form.name.trim(),
      code: deptDialog.form.code.trim(),
      parentId: deptDialog.form.parentId || null,
      leader: deptDialog.form.leader.trim(),
      establishment: Number(deptDialog.form.establishment) || 0,
      location: deptDialog.form.location.trim()
    }
    const result = await props.saveDepartment(
      deptDialog.mode === 'edit' ? deptDialog.id : '',
      payload
    )
    deptDialog.open = false
    emit('saved', { type: 'department', mode: deptDialog.mode, item: result })
  } catch (e) {
    deptDialog.error = e.message || '部门保存失败'
  } finally {
    deptDialog.saving = false
  }
}

function openPosDialog(position) {
  posDialog.error = ''
  posDialog.saving = false
  if (position) {
    posDialog.id = position.id
    posDialog.form = {
      name: position.name,
      departmentId: position.departmentId || selected.value?.id || '',
      level: position.level || '',
      code: position.code || '',
      establishment: position.establishment
    }
  } else {
    posDialog.id = ''
    posDialog.form = {
      name: '',
      departmentId: selected.value?.id || '',
      level: 'P4-P6',
      code: '',
      establishment: 1
    }
  }
  posDialog.open = true
}

async function submitPosition() {
  if (!posDialog.form.name.trim()) {
    posDialog.error = '请输入岗位名称'
    return
  }
  if (!posDialog.form.departmentId) {
    posDialog.error = '请选择所属部门'
    return
  }
  if (Number(posDialog.form.establishment) < 1) {
    posDialog.error = '编制人数至少为 1'
    return
  }
  if (!props.savePosition) {
    return
  }
  posDialog.saving = true
  posDialog.error = ''
  try {
    const result = await props.savePosition(posDialog.id, {
      name: posDialog.form.name.trim(),
      departmentId: posDialog.form.departmentId,
      level: posDialog.form.level.trim(),
      code: posDialog.form.code.trim(),
      establishment: Number(posDialog.form.establishment) || 1
    })
    posDialog.open = false
    emit('saved', { type: 'position', item: result })
  } catch (e) {
    posDialog.error = e.message || '岗位保存失败'
  } finally {
    posDialog.saving = false
  }
}
</script>

<template>
  <section class="hcm-org-layout">
    <aside class="hcm-card hcm-org-side">
      <div class="hcm-card-head">
        <h3>组织架构</h3>
        <span class="hcm-muted">{{ totals?.departmentCount || 0 }} 个部门</span>
      </div>

      <div class="hcm-search">
        <input v-model="keyword" type="search" placeholder="搜索部门 / 编码 / 负责人" aria-label="搜索部门" />
        <button v-if="keyword" class="hcm-btn small" type="button" @click="keyword = ''">清空</button>
      </div>

      <div v-if="totals" class="hcm-org-totals">
        <div><span>在职</span><b>{{ totals.headcount }}</b></div>
        <div><span>编制</span><b>{{ totals.establishment }}</b></div>
        <div><span>空缺</span><b>{{ totals.vacancy }}</b></div>
        <div v-if="totals.probation !== undefined"><span>试用期</span><b>{{ totals.probation }}</b></div>
      </div>

      <StatusState v-if="loading" state="loading" title="正在加载组织架构…" />
      <StatusState
        v-else-if="error"
        state="error"
        title="组织架构加载失败"
        :description="error"
        @retry="emit('retry')"
      />
      <StatusState
        v-else-if="!filteredTree.length"
        state="empty"
        title="没有匹配的部门"
        description="尝试更换关键词，或清空搜索查看完整架构。"
      >
        <template #action>
          <button class="hcm-btn" type="button" @click="keyword = ''">清空搜索</button>
        </template>
      </StatusState>

      <ul v-else class="hcm-tree" role="tree" aria-label="组织架构树">
        <OrgTreeNode
          v-for="node in filteredTree"
          :key="node.id"
          :node="node"
          :selected-id="selected?.id || ''"
          :expanded-ids="effectiveExpanded"
          @select="emit('select', $event)"
          @toggle="toggle"
        />
      </ul>

      <p class="hcm-muted hcm-org-foot">
        编制口径：在职 + 试用期，含下级部门；不含待入职与已离职。
      </p>
    </aside>

    <div class="hcm-org-main">
      <div class="hcm-card">
        <div class="hcm-card-head wrap">
          <div class="hcm-dept-title">
            <h3>{{ selected?.name || '请选择部门' }}</h3>
            <span v-if="selected" class="hcm-code">{{ selected.code }}</span>
            <span v-if="selected" class="hcm-muted">{{ selected.leader }} · {{ selected.location }}</span>
          </div>
          <div class="hcm-actions">
            <button
              v-if="canEmployeeWrite"
              class="hcm-btn primary small"
              type="button"
              @click="emit('onboard')"
            >
              入职办理
            </button>
            <template v-if="canOrgWrite">
              <button class="hcm-btn small" type="button" @click="openDeptDialog('create')">新建部门</button>
              <button
                v-if="selected"
                class="hcm-btn small"
                type="button"
                @click="openDeptDialog('edit', selected)"
              >
                编辑部门
              </button>
              <button class="hcm-btn small" type="button" @click="openPosDialog(null)">新增岗位</button>
            </template>
          </div>
        </div>

        <div v-if="selected" class="hcm-dept-stats">
          <div class="hcm-stat">
            <span>在职人数</span>
            <b>{{ selected.headcount }}</b>
          </div>
          <div class="hcm-stat">
            <span>核定编制</span>
            <b>{{ selected.establishment }}</b>
          </div>
          <div class="hcm-stat">
            <span>编制空缺</span>
            <b>{{ selected.vacancy }}</b>
          </div>
          <div class="hcm-stat">
            <span>编制使用率</span>
            <b>{{ usage }}%</b>
          </div>
          <div class="hcm-meter big" aria-hidden="true">
            <span :style="{ width: `${usage}%` }"></span>
          </div>
        </div>
      </div>

      <div class="hcm-card">
        <div class="hcm-card-head">
          <h3>岗位与编制</h3>
          <span class="hcm-muted">共 {{ selected?.positions?.length || 0 }} 个岗位</span>
        </div>
        <div v-if="selected?.positions?.length" class="hcm-table-wrap">
          <table class="hcm-table">
            <thead>
              <tr>
                <th>岗位</th>
                <th>职级</th>
                <th>在职</th>
                <th>编制</th>
                <th>空缺</th>
                <th>使用率</th>
                <th v-if="canOrgWrite" class="right">操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="position in selected.positions" :key="position.id">
                <td>
                  <div class="hcm-cell-main">{{ position.name }}</div>
                  <div class="hcm-muted hcm-cell-sub">{{ position.code }}</div>
                </td>
                <td>{{ position.level }}</td>
                <td>{{ position.headcount }}</td>
                <td>{{ position.establishment }}</td>
                <td>{{ position.vacancy }}</td>
                <td>
                  <div class="hcm-meter">
                    <span
                      :style="{
                        width: `${position.establishment ? Math.min(100, Math.round((position.headcount / position.establishment) * 100)) : 0}%`
                      }"
                    ></span>
                  </div>
                </td>
                <td v-if="canOrgWrite" class="right">
                  <button class="hcm-btn small" type="button" @click="openPosDialog(position)">编辑</button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <p v-else class="hcm-muted hcm-empty-line">该部门暂无岗位编制记录。</p>
      </div>
    </div>

    <div v-if="deptDialog.open" class="hcm-mask" @click.self="deptDialog.open = false">
      <div class="hcm-modal" role="dialog" aria-modal="true" aria-label="部门信息">
        <div class="hcm-modal-head">
          <h3>{{ deptDialog.mode === 'edit' ? '编辑部门' : '新建部门' }}</h3>
          <button class="hcm-icon-btn" type="button" aria-label="关闭" @click="deptDialog.open = false">×</button>
        </div>
        <div class="hcm-modal-body">
          <div class="hcm-form-grid">
            <label class="hcm-field">
              <span>部门名称 *</span>
              <input v-model="deptDialog.form.name" placeholder="如：解决方案部" />
            </label>
            <label class="hcm-field">
              <span>部门编码 *</span>
              <input v-model="deptDialog.form.code" placeholder="如：RD-SOL" />
            </label>
            <label v-if="deptDialog.mode === 'create'" class="hcm-field">
              <span>上级部门</span>
              <select v-model="deptDialog.form.parentId">
                <option value="">作为一级部门</option>
                <option v-for="item in flatDepartments" :key="item.id" :value="item.id">
                  {{ '　'.repeat(item.depth) }}{{ item.name }}
                </option>
              </select>
            </label>
            <label class="hcm-field">
              <span>负责人</span>
              <input v-model="deptDialog.form.leader" placeholder="部门负责人" />
            </label>
            <label class="hcm-field">
              <span>核定编制</span>
              <input v-model="deptDialog.form.establishment" type="number" min="0" />
            </label>
            <label class="hcm-field">
              <span>办公地点</span>
              <input v-model="deptDialog.form.location" placeholder="如：上海" />
            </label>
          </div>
          <p v-if="deptDialog.error" class="hcm-form-error" role="alert">{{ deptDialog.error }}</p>
        </div>
        <div class="hcm-modal-foot">
          <button class="hcm-btn" type="button" @click="deptDialog.open = false">取消</button>
          <button class="hcm-btn primary" type="button" :disabled="deptDialog.saving" @click="submitDepartment">
            {{ deptDialog.saving ? '保存中…' : '保存' }}
          </button>
        </div>
      </div>
    </div>

    <div v-if="posDialog.open" class="hcm-mask" @click.self="posDialog.open = false">
      <div class="hcm-modal" role="dialog" aria-modal="true" aria-label="岗位信息">
        <div class="hcm-modal-head">
          <h3>{{ posDialog.id ? '编辑岗位' : '新增岗位' }}</h3>
          <button class="hcm-icon-btn" type="button" aria-label="关闭" @click="posDialog.open = false">×</button>
        </div>
        <div class="hcm-modal-body">
          <div class="hcm-form-grid">
            <label class="hcm-field">
              <span>岗位名称 *</span>
              <input v-model="posDialog.form.name" placeholder="如：解决方案架构师" />
            </label>
            <label class="hcm-field">
              <span>所属部门 *</span>
              <select v-model="posDialog.form.departmentId">
                <option value="">请选择部门</option>
                <option v-for="item in flatDepartments" :key="item.id" :value="item.id">
                  {{ '　'.repeat(item.depth) }}{{ item.name }}
                </option>
              </select>
            </label>
            <label class="hcm-field">
              <span>职级</span>
              <input v-model="posDialog.form.level" placeholder="如：P6" />
            </label>
            <label class="hcm-field">
              <span>岗位编码</span>
              <input v-model="posDialog.form.code" placeholder="留空自动生成" />
            </label>
            <label class="hcm-field">
              <span>编制人数 *</span>
              <input v-model="posDialog.form.establishment" type="number" min="1" />
            </label>
          </div>
          <p v-if="posDialog.error" class="hcm-form-error" role="alert">{{ posDialog.error }}</p>
        </div>
        <div class="hcm-modal-foot">
          <button class="hcm-btn" type="button" @click="posDialog.open = false">取消</button>
          <button class="hcm-btn primary" type="button" :disabled="posDialog.saving" @click="submitPosition">
            {{ posDialog.saving ? '保存中…' : '保存' }}
          </button>
        </div>
      </div>
    </div>
  </section>
</template>
