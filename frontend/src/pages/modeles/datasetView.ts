import type { ModelInfo, ModelType, SensorDto, VariableDto } from '../../api/types'
import { MODEL_ORDER } from '../../config/models'
import { MAIN_VARIABLE_NAMES } from '../../config/stationDisplay'
import { formatUnit } from '../../lib/format'
import { cardNumber, datasetOf, valueDecimals } from '../carte/model'
import { testScores, type TestScores } from '../previsions/comparison'

export const DATASETS = ['UCI_AIR_QUALITY', 'JENA_CLIMATE'] as const
export type DatasetKey = (typeof DATASETS)[number]

export const DATASET_TOGGLE_LABELS: Record<DatasetKey, string> = {
  UCI_AIR_QUALITY: "Qualité de l'air",
  JENA_CLIMATE: 'Climat',
}

export interface ModelVariable {
  /** Column name in the model's features. */
  name: string
  /** Sensor variable at the same position, when a station replays the dataset. */
  code: string | undefined
  label: string
  unit: string
  main: boolean
}

export interface DatasetView {
  dataset: DatasetKey
  types: ModelType[]
  models: Partial<Record<ModelType, ModelInfo>>
  sensors: SensorDto[]
  sensor: SensorDto | undefined
  scores: TestScores
  variables: ModelVariable[]
  main: ModelVariable | undefined
  /** « CO », « température » */
  mainName: string
  unit: string
  decimals: number
}

/** Model variables are matched to the station's variables by position, never by name. */
export function datasetView(dataset: DatasetKey, allModels: ModelInfo[], allSensors: SensorDto[], variableInfo: Map<string, VariableDto>): DatasetView {
  const list = allModels.filter((m) => m.dataset.toUpperCase() === dataset)
  const models: Partial<Record<ModelType, ModelInfo>> = {}
  for (const type of MODEL_ORDER) {
    const info = list.find((m) => m.modelType.toUpperCase() === type)
    if (info) models[type] = info
  }
  const types = MODEL_ORDER.filter((t) => models[t])
  const sensors = allSensors.filter((s) => datasetOf(s) === dataset).sort((a, b) => a.code.localeCompare(b.code))
  const sensor = sensors[0]
  const reference = models.TRANSFORMER ?? models.GRU ?? list[0]

  const variables: ModelVariable[] = (reference?.variables ?? []).map((name, index) => {
    const code = sensor?.variableCodes[index]
    const info = code ? variableInfo.get(code) : undefined
    return {
      name,
      code,
      label: info?.label ?? code ?? name,
      unit: formatUnit(info?.unit),
      main: name === reference?.target,
    }
  })
  const main = variables.find((v) => v.main)
  const mainName = main ? (MAIN_VARIABLE_NAMES[main.code ?? ''] ?? main.code ?? main.name) : '—'

  return {
    dataset,
    types,
    models,
    sensors,
    sensor,
    scores: testScores(list),
    variables,
    main,
    mainName,
    unit: main?.unit ?? '',
    decimals: valueDecimals(cardNumber(reference, 'threshold_p90')),
  }
}
