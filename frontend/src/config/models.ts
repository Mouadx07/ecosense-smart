import type { ModelType } from '../api/types'

export type ModelShape = 'circle' | 'square' | 'triangle'

export interface ModelDescription {
  label: string
  shape: ModelShape
  /** Not served by the API: the notebook's architecture, kept here for the UI. */
  architecture: string
  extension: boolean
}

export const MODEL_ORDER: ModelType[] = ['GRU', 'TRANSFORMER', 'TRANSFORMER_MT']

export const MODELS: Record<ModelType, ModelDescription> = {
  GRU: {
    label: 'GRU',
    shape: 'circle',
    architecture: 'Récurrent · 1 couche · 32 unités',
    extension: false,
  },
  TRANSFORMER: {
    label: 'Transformer',
    shape: 'square',
    architecture: 'Attention · 4 têtes · dimension 64',
    extension: false,
  },
  TRANSFORMER_MT: {
    label: 'Multitâche',
    shape: 'triangle',
    architecture: 'Transformer + tête de probabilité',
    extension: true,
  },
}
