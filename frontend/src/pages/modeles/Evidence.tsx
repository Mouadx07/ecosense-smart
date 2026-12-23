import './Evidence.css'

interface Figure {
  file: string
  alt: string
  caption: string
}

const FIGURES: Figure[] = [
  {
    file: 'air_quality_conformal_band_v31_dark.png',
    alt: 'Prévision du CO à +6 h avec intervalle conforme 90 % sur le jeu de test',
    caption: "L'intervalle 90 % suit les pics de CO",
  },
  {
    file: 'probability_reliability_v31_dark.png',
    alt: 'Diagramme de fiabilité de la probabilité de dépassement à +6 h',
    caption: 'Une probabilité annoncée de 0,7 se réalise environ 7 fois sur 10',
  },
  {
    file: 'air_quality_feature_ablation_v31_dark.png',
    alt: 'Ablation des améliorations, erreur à +6 h',
    caption: "L'ancrage saisonnier apporte le plus grand gain",
  },
  {
    file: 'air_quality_permutation_importance_v31_dark.png',
    alt: 'Importance des variables par permutation',
    caption: 'Le CO passé et son capteur pèsent le plus',
  },
]

export function Evidence() {
  return (
    <section className="evidence" aria-labelledby="evidence-title">
      <div className="evidence__head">
        <h2 id="evidence-title">Preuves</h2>
        <span>prévision du CO · figures du notebook, jeu de test</span>
      </div>
      <div className="evidence__grid">
        {FIGURES.map((figure) => (
          <figure key={figure.file} className="evidence__figure panel">
            <img src={`/model-card/${figure.file}`} alt={figure.alt} loading="lazy" />
            <figcaption>{figure.caption}</figcaption>
          </figure>
        ))}
      </div>
    </section>
  )
}
