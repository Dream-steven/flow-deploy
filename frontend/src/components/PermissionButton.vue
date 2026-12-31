<script setup lang="ts">
import { computed } from 'vue'
import { useUserStore } from '@/stores/user'

const props = defineProps<{
  /** 所需权限点 */
  permission?: string
  /** 允许的角色 */
  roles?: string[]
}>()

const userStore = useUserStore()

const allowed = computed(() => {
  if (props.roles && props.roles.length > 0) {
    const role = userStore.role
    if (!role || !props.roles.includes(role)) return false
  }
  if (props.permission) {
    if (!userStore.hasPermission(props.permission)) return false
  }
  return true
})
</script>

<template>
  <span v-if="allowed"><slot /></span>
</template>
