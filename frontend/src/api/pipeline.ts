import { del, get, patch, post, put } from './http'
import type {
  PageResult,
  PipelineCreateRequest,
  PipelineDetail,
  PipelineListItem,
  StageCode,
  StageSchemaItem,
  VariablePreviewRequest,
  VariablePreviewResult
} from './types'

export interface PipelineQuery {
  page?: number
  size?: number
  keyword?: string
  status?: number
  ownerId?: number
  sort?: string
}

export interface PipelineCreateResult {
  id: number
  pipelineKey: string
}

export function listPipelines(params: PipelineQuery): Promise<PageResult<PipelineListItem>> {
  return get<PageResult<PipelineListItem>>('/pipelines', { params })
}

export function createPipeline(data: PipelineCreateRequest): Promise<PipelineCreateResult> {
  return post<PipelineCreateResult>('/pipelines', data)
}

export function getPipeline(id: number): Promise<PipelineDetail> {
  return get<PipelineDetail>(`/pipelines/${id}`)
}

export function updatePipeline(id: number, data: PipelineCreateRequest): Promise<PipelineDetail> {
  return put<PipelineDetail>(`/pipelines/${id}`, data)
}

export function updatePipelineStatus(id: number, status: number): Promise<void> {
  return patch<void>(`/pipelines/${id}/status`, { status })
}

export function deletePipeline(id: number): Promise<void> {
  return del<void>(`/pipelines/${id}`)
}

export function getStageSchema(id: number, stageCode?: StageCode): Promise<StageSchemaItem[]> {
  return get<StageSchemaItem[]>(`/pipelines/${id}/stage-schema`, { params: { stageCode } })
}

export function previewVariables(
  id: number,
  data: VariablePreviewRequest
): Promise<VariablePreviewResult> {
  return post<VariablePreviewResult>(`/pipelines/${id}/variables/preview`, data)
}
