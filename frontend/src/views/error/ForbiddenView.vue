<script setup lang="ts">
import { useRouter } from 'vue-router'

const router = useRouter()
</script>

<template>
  <div class="error-page">
    <el-result icon="warning" title="403" sub-title="你没有访问该页面的权限，请联系系统管理员分配角色">
      <template #extra>
        <el-button type="primary" @click="router.push('/dashboard')">返回总览</el-button>
        <el-button @click="router.push('/login')">重新登录</el-button>
      </template>
    </el-result>
  </div>
</template>

<style scoped>
.error-page {
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
}
</style>
