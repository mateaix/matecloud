<template>
  <DefaultTheme.Layout>
    <template #doc-before>
      <DocPageKicker />
    </template>
  </DefaultTheme.Layout>
</template>

<script setup lang="ts">
import DefaultTheme from 'vitepress/theme'
import DocPageKicker from './components/DocPageKicker.vue'
</script>
