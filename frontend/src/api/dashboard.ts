import { get } from './http'
import type {
  DashboardSummary,
  DurationDistributionResult,
  StageFailureResult,
  SuccessTrendResult
} from './types'

export interface DashboardQuery {
  pipelineId?: number
  envCode?: string
  from: string
  to: string
}

export function getSummary(params: DashboardQuery): Promise<DashboardSummary> {
  return get<DashboardSummary>('/dashboard/summary', { params })
}

export function getSuccessTrend(
  params: DashboardQuery & { granularity: 'DAY' | 'WEEK' }
): Promise<SuccessTrendResult> {
  return get<SuccessTrendResult>('/dashboard/success-trend', { params })
}

export function getDurationDistribution(
  params: DashboardQuery & { dimension: 'PIPELINE' | 'ENV' | 'STAGE' }
): Promise<DurationDistributionResult> {
  return get<DurationDistributionResult>('/dashboard/duration-distribution', { params })
}

export function getStageFailure(params: DashboardQuery): Promise<StageFailureResult> {
  return get<StageFailureResult>('/dashboard/stage-failure', { params })
}
