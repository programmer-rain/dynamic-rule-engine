<!-- Copyright (c) 2026 Rain的Java大神之路 -->
<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { ruleApi } from '@/api'
import { useEditorStore } from '@/stores/editor'
import type { EngineResult, ExecutionLog, GroupNode } from '@/types/rule'

const props = defineProps<{ sceneCode: string; getRoot: () => GroupNode }>()
const store = useEditorStore()
const result = ref<EngineResult | null>(null)
const logs = ref<ExecutionLog[]>([])
const loading = ref(false)
const userId = ref(1001)
let sequence = 0
let controller: AbortController | undefined

const samples = {
  hit: {
    'order.amount': 8000,
    'order.count30d': 5,
    'order.channel': 'APP',
    'user.level': 'GOLD',
    'user.riskScore': 35,
    'user.isVip': true,
    'user.city': 'BJ',
    'user.tags': ['new_user', 'active'],
  },
  miss: {
    'order.amount': 80,
    'order.count30d': 0,
    'order.channel': 'WEB',
    'user.level': 'NEW',
    'user.riskScore': 20,
    'user.isVip': false,
    'user.city': 'SH',
    'user.tags': [],
  },
  risk: {
    'order.amount': 9000,
    'order.count30d': 6,
    'order.channel': 'APP',
    'user.level': 'NEW',
    'user.riskScore': 90,
    'user.isVip': false,
    'user.city': 'BJ',
    'user.tags': ['new_user'],
  },
}
const factsText = ref(JSON.stringify(samples.hit, null, 2))

function facts() {
  const value = JSON.parse(factsText.value)
  if (typeof value !== 'object' || value === null || Array.isArray(value)) throw new Error('facts 必须是 JSON 对象')
  return value as Record<string, unknown>
}

function applySample(name: keyof typeof samples) {
  factsText.value = JSON.stringify(samples[name], null, 2)
  store.setTraces({})
  result.value = null
}

function format() {
  try {
    factsText.value = JSON.stringify(facts(), null, 2)
  } catch (error) {
    ElMessage.error((error as Error).message)
  }
}

async function dryRun() {
  const current = ++sequence
  controller?.abort()
  controller = new AbortController()
  loading.value = true
  try {
    const response = await ruleApi.dryRun(props.getRoot(), facts(), controller.signal)
    if (current !== sequence) return
    result.value = response
    store.setTraces(response.traces)
  } catch (error) {
    if ((error as Error).name !== 'AbortError') ElMessage.error((error as Error).message)
  } finally {
    if (current === sequence) loading.value = false
  }
}

async function execute() {
  loading.value = true
  try {
    const response = await ruleApi.execute(
      props.sceneCode,
      `DEMO_${Date.now()}`,
      userId.value,
      facts(),
    )
    result.value = response
    store.setTraces(response.traces)
    logs.value = await ruleApi.traces()
    ElMessage.success('模拟执行完成，动作未产生真实副作用')
  } catch (error) {
    ElMessage.error((error as Error).message)
  } finally {
    loading.value = false
  }
}

onMounted(async () => {
  try {
    logs.value = await ruleApi.traces()
  } catch {
    logs.value = []
  }
})
</script>

<template>
  <aside class="dry-run-panel">
    <div class="section-heading">
      <div>
        <span class="eyebrow">TEST BENCH</span>
        <h3>试算与命中归因</h3>
      </div>
      <button class="text-button" @click="format">格式化</button>
    </div>

    <div class="sample-buttons">
      <button @click="applySample('hit')">营销命中</button>
      <button @click="applySample('miss')">未命中</button>
      <button @click="applySample('risk')">风控拦截</button>
    </div>

    <el-input
      v-model="factsText"
      type="textarea"
      :rows="15"
      class="facts-editor"
      spellcheck="false"
      @change="store.setTraces({})"
    />

    <el-button type="primary" :loading="loading" class="run-button" @click="dryRun">只读试算</el-button>
    <div class="execute-row">
      <el-input-number v-model="userId" :min="1" :controls="false" />
      <el-button :loading="loading" @click="execute">执行当前场景模拟</el-button>
    </div>
    <p class="panel-tip">只读试算使用当前草稿；场景模拟使用已发布快照并写审计日志。</p>

    <section v-if="result" class="result-card" :class="result.hit ? 'is-hit' : 'is-miss'">
      <div class="result-summary">
        <strong>{{ result.hit ? '规则命中' : '规则未命中' }}</strong>
        <span>{{ result.costMs }} ms</span>
      </div>
      <p>{{ result.message }}</p>
      <div v-for="action in result.actions" :key="`${action.ruleCode}-${action.type}`" class="result-action">
        <code>{{ action.type }}</code>
        <span>{{ action.ruleCode }}</span>
      </div>
      <div v-for="hit in result.hits" :key="`${hit.ruleCode}-${hit.version}`" class="hit-row">
        <span>{{ hit.ruleName }}</span>
        <b>{{ hit.matched ? '命中' : '未命中' }} · v{{ hit.version }}</b>
      </div>
    </section>

    <section class="recent-logs">
      <h4>最近执行日志</h4>
      <div v-for="log in logs.slice(0, 5)" :key="log.id" class="log-row">
        <span>{{ log.bizNo }}</span>
        <b :class="log.hit ? 'success-text' : ''">{{ log.hit ? 'HIT' : 'MISS' }}</b>
      </div>
      <p v-if="!logs.length" class="panel-tip">还没有正式模拟记录。</p>
    </section>
  </aside>
</template>
