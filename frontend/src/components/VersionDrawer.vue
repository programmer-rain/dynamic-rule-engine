<!-- Copyright (c) 2026 Rain的Java大神之路 -->
<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { ruleApi } from '@/api'
import type { RuleDto, VersionSnapshot } from '@/types/rule'

const props = defineProps<{ modelValue: boolean; rule: RuleDto | null }>()
const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  rolledBack: [rule: RuleDto]
}>()

const versions = ref<VersionSnapshot[]>([])
const selectedVersion = ref<number>()
const loading = ref(false)
const selected = computed(() => versions.value.find(item => item.version === selectedVersion.value))

watch(() => [props.modelValue, props.rule?.id], async ([visible]) => {
  if (!visible || !props.rule?.id) return
  loading.value = true
  try {
    versions.value = await ruleApi.versions(props.rule.id)
    selectedVersion.value = versions.value[0]?.version
  } catch (error) {
    ElMessage.error((error as Error).message)
  } finally {
    loading.value = false
  }
}, { immediate: true })

function pretty(value: unknown) {
  return JSON.stringify(value, null, 2)
}

async function rollback(version: number) {
  if (!props.rule?.id) return
  await ElMessageBox.confirm(`确定回滚到 v${version} 吗？当前草稿会被该发布快照替换。`, '版本回滚', {
    confirmButtonText: '确认回滚',
    cancelButtonText: '取消',
    type: 'warning',
  })
  try {
    const rule = await ruleApi.rollback(props.rule.id, version)
    ElMessage.success(`已回滚到 v${version}`)
    emit('rolledBack', rule)
    emit('update:modelValue', false)
  } catch (error) {
    ElMessage.error((error as Error).message)
  }
}
</script>

<template>
  <el-drawer
    :model-value="modelValue"
    title="发布版本与回滚"
    size="760px"
    @update:model-value="emit('update:modelValue', $event)"
  >
    <div v-loading="loading" class="version-layout">
      <aside class="version-list">
        <button
          v-for="item in versions"
          :key="item.id"
          :class="{ active: selectedVersion === item.version }"
          @click="selectedVersion = item.version"
        >
          <strong>v{{ item.version }}</strong>
          <span>{{ item.publishedBy }} · {{ item.publishedTime.replace('T', ' ').slice(0, 19) }}</span>
        </button>
        <el-empty v-if="!versions.length && !loading" description="还没有发布版本" :image-size="60" />
      </aside>
      <section v-if="selected" class="version-detail">
        <div class="section-heading">
          <div>
            <span class="eyebrow">IMMUTABLE SNAPSHOT</span>
            <h3>v{{ selected.version }} 快照对比</h3>
          </div>
          <el-button type="primary" plain @click="rollback(selected.version)">回滚到此版本</el-button>
        </div>
        <div class="diff-grid">
          <div>
            <h4>当前草稿</h4>
            <pre>{{ pretty(rule?.root) }}</pre>
          </div>
          <div>
            <h4>发布快照</h4>
            <pre>{{ pretty(selected.root) }}</pre>
          </div>
        </div>
        <h4>快照动作</h4>
        <pre>{{ pretty(selected.actions) }}</pre>
      </section>
    </div>
  </el-drawer>
</template>
