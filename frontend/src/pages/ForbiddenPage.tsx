import { Link } from 'react-router'
import { PageHeader } from '../ui/PageHeader'
import './ForbiddenPage.css'

export function ForbiddenPage() {
  return (
    <>
      <PageHeader
        title="Accès réservé aux administrateurs"
        description="Cette page est disponible uniquement avec le rôle administrateur."
      />
      <Link className="forbidden__link" to="/">
        Retour à la carte
      </Link>
    </>
  )
}
