import { PageHeader } from '../ui/PageHeader'
import { TechSwitch } from '../ui/TechSwitch'

export function PlaceholderPage({ title, description }: { title: string; description: string }) {
  return <PageHeader title={title} description={description} actions={<TechSwitch />} />
}
