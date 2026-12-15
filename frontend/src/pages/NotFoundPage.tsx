import { Link } from 'react-router'
import { PageHeader } from '../ui/PageHeader'
import './ForbiddenPage.css'

export function NotFoundPage() {
  return (
    <>
      <PageHeader title="Page introuvable" description="Cette adresse ne correspond à aucune page." />
      <Link className="forbidden__link" to="/">
        Retour à la carte
      </Link>
    </>
  )
}
