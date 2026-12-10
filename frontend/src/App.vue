<!-- Copyright (c) 2026 Rain的Java大神之路 -->
<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { ruleApi } from '@/api'
import { blankRoot, useEditorStore } from '@/stores/editor'
import type { FieldMeta, GroupNode, RuleDto } from '@/types/rule'
import RuleNodeEditor from '@/components/RuleNodeEditor.vue'
import ActionEditor from '@/components/ActionEditor.vue'
import DryRunPanel from '@/components/DryRunPanel.vue'
import VersionDrawer from '@/components/VersionDrawer.vue'

const editor = useEditorStore()
const rules = ref<RuleDto[]>([])
const metas = ref<FieldMeta[]>([])
const keyword = ref('')
const sceneFilter = ref('ALL')
const loading = ref(false)
const backendReady = ref(false)
const publishVisible = ref(false)
const versionVisible = ref(false)
const grayRatio = ref(100)

function newRule(): RuleDto {
  return {
    id: null,
    ruleCode: 'MARKETING_NEW_RULE',
    ruleName: '未命名教学规则',
    sceneCode: 'MARKETING',
    description: '描述这条规则解决什么业务问题',
    priority: 100,
    terminateOnHit: false,
    status: 'DRAFT',
    version: 1,
    root: blankRoot(),
    actions: [{ type: 'TAG', params: { simulated: true } }],
    grayRatio: 100,
    stableVersion: null,
    publishedVersion: null,
    updatedBy: 'demo-ui',
    updateTime: null,
  }
}

const current = ref<RuleDto>(newRule())
const selectedId = computed(() => current.value.id)
const filteredRules = computed(() => rules.value.filter(rule => {
  const matchesScene = sceneFilter.value === 'ALL' || rule.sceneCode === sceneFilter.value
  const text = `${rule.ruleName}${rule.ruleCode}`.toLowerCase()
  return matchesScene && text.includes(keyword.value.toLowerCase())
}))
const publishedCount = computed(() => rules.value.filter(rule => rule.publishedVersion !== null).length)
const hitStrategy = computed({
  get: () => current.value.terminateOnHit,
  set: value => {
    current.value.terminateOnHit = value
    editor.dirty = true
  },
})

function createNew() {
  current.value = newRule()
  editor.load(current.value.root)
}

async function selectRule(rule: RuleDto, force = false) {
  if (!force && editor.dirty && rule.id !== current.value.id) {
    try {
      await ElMessageBox.confirm('当前草稿尚未保存，切换后将丢失修改。', '切换规则', {
        confirmButtonText: '放弃修改并切换', cancelButtonText: '留在这里', type: 'warning',
      })
    } catch {
      return
    }
  }
  try {
    const full = await ruleApi.get(rule.id!)
    current.value = full
    editor.load(full.root)
  } catch (error) {
    ElMessage.error((error as Error).message)
  }
}

function upsertRule(rule: RuleDto) {
  const index = rules.value.findIndex(item => item.id === rule.id)
  if (index >= 0) rules.value[index] = rule
  else rules.value.unshift(rule)
}

async function initialize() {
  loading.value = true
  try {
    const [ruleList, fieldList] = await Promise.all([ruleApi.list(), ruleApi.meta()])
    rules.value = ruleList
    metas.value = fieldList
    backendReady.value = true
    const first = ruleList.find(rule => rule.sceneCode === 'MARKETING') || ruleList[0]
    if (first) await selectRule(first, true)
    else createNew()
  } catch (error) {
    backendReady.value = false
    ElMessage.error(`后端连接失败：${(error as Error).message}。请先启动 8080 服务。`)
    createNew()
  } finally {
    loading.value = false
  }
}

async function save(): Promise<RuleDto | null> {
  const error = editor.validate()
  if (error) {
    ElMessage.warning(error)
    return null
  }
  if (!current.value.actions.length) {
    ElMessage.warning('至少添加一个命中动作')
    return null
  }
  loading.value = true
  try {
    current.value.root = editor.toDsl() as GroupNode
    const saved = await ruleApi.save(current.value)
    current.value = saved
    upsertRule(saved)
    editor.load(saved.root)
    ElMessage.success('草稿已保存，版本号已更新')
    return saved
  } catch (error) {
    ElMessage.error((error as Error).message)
    return null
  } finally {
    loading.value = false
  }
}

function openPublish() {
  if (!current.value.id) {
    ElMessage.warning('请先保存草稿再发布')
    return
  }
  if (editor.dirty) {
    ElMessage.warning('当前有未保存修改，请先保存')
    return
  }
  grayRatio.value = current.value.stableVersion === null ? 100 : current.value.grayRatio
  publishVisible.value = true
}

async function publish() {
  if (!current.value.id) return
  loading.value = true
  try {
    const published = await ruleApi.publish(current.value.id, current.value.version, grayRatio.value)
    current.value = published
    upsertRule(published)
    editor.load(published.root)
    publishVisible.value = false
    ElMessage.success(grayRatio.value === 100 ? '已全量发布并刷新本地快照' : `已发布灰度版本，流量比例 ${grayRatio.value}%`)
  } catch (error) {
    ElMessage.error((error as Error).message)
  } finally {
    loading.value = false
  }
}

async function removeRule() {
  if (!current.value.id) {
    createNew()
    return
  }
  await ElMessageBox.confirm(`确定删除「${current.value.ruleName}」吗？发布快照也会一并删除。`, '删除规则', {
    confirmButtonText: '确认删除', cancelButtonText: '取消', type: 'warning',
  })
  try {
    await ruleApi.remove(current.value.id)
    rules.value = rules.value.filter(rule => rule.id !== current.value.id)
    ElMessage.success('规则已删除')
    if (rules.value[0]) await selectRule(rules.value[0], true)
    else createNew()
  } catch (error) {
    ElMessage.error((error as Error).message)
  }
}

function rolledBack(rule: RuleDto) {
  current.value = rule
  upsertRule(rule)
  editor.load(rule.root)
  ElMessage.success('已加载回滚后的规则快照')
}

function keyboardSave(event: KeyboardEvent) {
  if ((event.ctrlKey || event.metaKey) && event.key.toLowerCase() === 's') {
    event.preventDefault()
    void save()
  }
}

onMounted(() => {
  void initialize()
  window.addEventListener('keydown', keyboardSave)
})
onUnmounted(() => window.removeEventListener('keydown', keyboardSave))
</script>

<template>
  <div class="app-shell">
    <header class="topbar">
      <div class="brand">
        <span class="brand-mark">R/</span>
        <div>
          <strong>RuleCraft</strong>
          <span>动态规则引擎实验室</span>
        </div>
      </div>
      <div class="topbar-center">
        <span>Vue 3 + TypeScript</span>
        <i />
        <span>Java 17 + Spring Boot</span>
        <i />
        <span>Aviator Sandbox</span>
      </div>
      <div class="backend-status" :class="{ online: backendReady }">
        <span />{{ backendReady ? '引擎已连接' : '引擎未连接' }}
      </div>
    </header>

    <div class="workspace">
      <aside class="rule-sidebar">
        <div class="sidebar-heading">
          <div>
            <span class="eyebrow light">RULE LIBRARY</span>
            <h2>规则库</h2>
          </div>
          <button class="new-rule-button" @click="createNew">新建</button>
        </div>

        <div class="sidebar-stats">
          <div><strong>{{ rules.length }}</strong><span>全部规则</span></div>
          <div><strong>{{ publishedCount }}</strong><span>已有发布</span></div>
        </div>

        <el-input v-model="keyword" placeholder="搜索名称或编码" clearable class="rule-search" />
        <div class="scene-filter">
          <button
            v-for="scene in ['ALL', 'MARKETING', 'RISK', 'APPROVAL']"
            :key="scene"
            :class="{ active: sceneFilter === scene }"
            @click="sceneFilter = scene"
          >{{ scene === 'ALL' ? '全部' : scene }}</button>
        </div>

        <div class="rule-list" v-loading="loading">
          <button
            v-for="rule in filteredRules"
            :key="rule.id ?? rule.ruleCode"
            class="rule-card"
            :class="{ active: selectedId === rule.id }"
            @click="selectRule(rule)"
          >
            <span class="rule-scene">{{ rule.sceneCode }}</span>
            <strong>{{ rule.ruleName }}</strong>
            <code>{{ rule.ruleCode }}</code>
            <div>
              <span :class="`status-${rule.status.toLowerCase()}`">{{ rule.status }}</span>
              <span>草稿 v{{ rule.version }}</span>
              <span v-if="rule.publishedVersion">运行 v{{ rule.publishedVersion }}</span>
            </div>
          </button>
          <el-empty v-if="!filteredRules.length" description="没有匹配的规则" :image-size="64" />
        </div>

        <div class="sidebar-note">
          <strong>教学提示</strong>
          <p>先修改条件并只读试算，再保存、发布，最后执行场景模拟观察版本变化。</p>
        </div>

        <div class="sidebar-promo">更多项目，请关注公众号：Rain的Java大神之路</div>
      </aside>

      <main class="editor-main">
        <section class="editor-titlebar">
          <div>
            <div class="title-line">
              <h1>{{ current.ruleName }}</h1>
              <span class="version-badge">v{{ current.version }}</span>
              <span v-if="editor.dirty" class="dirty-badge">未保存</span>
            </div>
            <code>{{ current.ruleCode }}</code>
          </div>
          <div class="toolbar">
            <el-button :disabled="!editor.history.length" @click="editor.undo()">撤销</el-button>
            <el-button @click="versionVisible = true" :disabled="!current.id">版本</el-button>
            <el-button type="primary" plain :loading="loading" @click="save">保存草稿</el-button>
            <el-button type="primary" :loading="loading" @click="openPublish">发布规则</el-button>
            <el-button type="danger" text @click="removeRule">删除</el-button>
          </div>
        </section>

        <section class="metadata-panel">
          <div class="metadata-grid">
            <label>规则名称<el-input v-model="current.ruleName" @input="editor.dirty = true" /></label>
            <label>规则编码<el-input v-model="current.ruleCode" @input="editor.dirty = true" /></label>
            <label>业务场景
              <el-select v-model="current.sceneCode" @change="editor.dirty = true">
                <el-option label="营销 MARKETING" value="MARKETING" />
                <el-option label="风控 RISK" value="RISK" />
                <el-option label="审批 APPROVAL" value="APPROVAL" />
              </el-select>
            </label>
            <label>优先级<el-input-number v-model="current.priority" :min="1" :max="9999" :controls="false" @change="editor.dirty = true" /></label>
          </div>
          <label class="description-field">规则说明<el-input v-model="current.description" @input="editor.dirty = true" /></label>
          <div class="strategy-line">
            <span>数值越小越先执行；同优先级按规则编码排序。</span>
            <el-checkbox v-model="hitStrategy">命中后终止后续规则</el-checkbox>
          </div>
        </section>

        <section class="tree-section">
          <div class="section-heading">
            <div>
              <span class="eyebrow">CONDITION TREE</span>
              <h3>满足什么条件</h3>
            </div>
            <span class="keyboard-hint">Ctrl / Cmd + S 保存</span>
          </div>
          <p class="section-tip">支持同组拖拽排序、AND / OR / NOT 嵌套与 Aviator 表达式。最大深度 5 层。</p>
          <RuleNodeEditor v-if="editor.rootId" :id="editor.rootId" :metas="metas" />
        </section>

        <ActionEditor v-model:actions="current.actions" @update:actions="editor.dirty = true" />
      </main>

      <DryRunPanel :scene-code="current.sceneCode" :get-root="() => editor.toDsl() as GroupNode" />
    </div>

    <el-dialog v-model="publishVisible" title="发布不可变规则快照" width="480px">
      <div class="publish-summary">
        <span>{{ current.ruleCode }}</span>
        <strong>草稿 v{{ current.version }}</strong>
      </div>
      <p>发布会先校验并预编译，再以原子快照替换运行版本。已有发布版本的规则可使用灰度。</p>
      <label class="gray-label">新版本流量比例：{{ grayRatio }}%</label>
      <el-slider v-model="grayRatio" :step="1" :min="0" :max="100" :disabled="current.stableVersion === null" />
      <div class="gray-marks"><span>0%</span><span>10%</span><span>50%</span><span>100% 全量</span></div>
      <p v-if="current.stableVersion === null" class="panel-tip">首次发布固定全量；后续发布可保留稳定版本做灰度。</p>
      <template #footer>
        <el-button @click="publishVisible = false">取消</el-button>
        <el-button type="primary" :loading="loading" @click="publish">确认发布</el-button>
      </template>
    </el-dialog>

    <VersionDrawer v-model="versionVisible" :rule="current" @rolled-back="rolledBack" />
  </div>
</template>
