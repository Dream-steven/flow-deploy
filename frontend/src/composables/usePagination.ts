import { computed, reactive } from 'vue'

export interface PaginationOptions {
  page?: number
  size?: number
}

export function usePagination(options: PaginationOptions = {}) {
  const state = reactive({
    page: options.page ?? 1,
    size: options.size ?? 20,
    total: 0
  })

  const hasNext = computed(() => state.page * state.size < state.total)

  function setTotal(total: number) {
    state.total = total
  }

  function reset() {
    state.page = 1
    state.total = 0
  }

  function onPageChange(page: number) {
    state.page = page
  }

  function onSizeChange(size: number) {
    state.size = size
    state.page = 1
  }

  return { state, hasNext, setTotal, reset, onPageChange, onSizeChange }
}
