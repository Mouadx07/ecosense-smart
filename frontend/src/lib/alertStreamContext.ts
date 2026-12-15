import { createContext } from 'react'

export const AlertStreamContext = createContext<{ connected: boolean }>({ connected: false })
