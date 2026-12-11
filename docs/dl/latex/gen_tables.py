"""Génère les tableaux LaTeX du rapport DL V3.1.1 à partir des CSV du notebook (aucune saisie manuelle)."""
import json, os
import numpy as np
import pandas as pd

R = os.environ.get("ECOSENSE_RESULTS", "results/")  # CSV produits par le notebook
OUT = "gen/"
os.makedirs(OUT, exist_ok=True)


def f(x, d=3):
    if x is None or (isinstance(x, float) and np.isnan(x)):
        return "--"
    return f"{x:.{d}f}"


def pm(m, s, d=3):
    return f"{m:.{d}f}" if (s is None or np.isnan(s)) else f"{m:.{d}f} $\\pm$ {s:.{d}f}"


import re
COMMA = re.compile(r"(?<=\d)\.(?=\d)")


def write(name, s):
    s = COMMA.sub(",", s)          # décimales à la française, comme dans le texte
    open(OUT + name, "w", encoding="utf-8").write(s)


def bold_min(vals, d=3):
    arr = np.array([v for v in vals])
    best = np.nanmin(arr)
    return [("\\textbf{" + f(v, d) + "}") if abs(v - best) < 1e-12 else f(v, d) for v in arr]


NAMES = {"Persistance": "Persistance", "RefJournaliere": "Référence journalière", "GRU": "GRU", "Transformer": "Transformer",
         "Transformer_MT": "Transformer multitâche"}

# ------------------------------------------------------------------ prévision cible (AQ et Jena)
def forecast_table(tag, target, fname):
    d = pd.read_csv(R + f"{tag}_forecast_all_v31.csv")
    d = d[d["variable"] == target]
    rows = []
    for m in ["Persistance", "RefJournaliere", "GRU", "Transformer", "Transformer_MT"]:
        if m in ["Persistance", "RefJournaliere"]:
            sub = d[d["model"] == m]
            rows.append((NAMES[m], {h: (sub[sub.horizon == h].MAE.iloc[0], np.nan, sub[sub.horizon == h].RMSE.iloc[0], np.nan,
                                         sub[sub.horizon == h].Bias.iloc[0]) for h in [1, 6, 24]}, False))
        else:
            sub = d[d["model"] == m]
            rows.append((NAMES[m].replace("Transformer multitâche", "Multitâche") + " (3 graines)", {h: (sub[sub.horizon == h].MAE.mean(), sub[sub.horizon == h].MAE.std(),
                                                       sub[sub.horizon == h].RMSE.mean(), sub[sub.horizon == h].RMSE.std(),
                                                       sub[sub.horizon == h].Bias.mean()) for h in [1, 6, 24]}, False))
            e = d[d["model"] == m + " (ens.)"]
            rows.append((NAMES[m].replace("Transformer multitâche", "Multitâche") + " (ensemble)", {h: (e[e.horizon == h].MAE.iloc[0], np.nan, e[e.horizon == h].RMSE.iloc[0], np.nan,
                                                       e[e.horizon == h].Bias.iloc[0]) for h in [1, 6, 24]}, True))
    # meilleure MAE par horizon parmi références et ensembles
    best = {h: min(v[h][0] for n, v, ens in rows if ens or "3 graines" not in n) for h in [1, 6, 24]}
    lines = []
    for n, v, ens in rows:
        cells = []
        for h in [1, 6, 24]:
            mae, mae_s, rmse, rmse_s, bias = v[h]
            mtxt = pm(mae, mae_s)
            if ("3 graines" not in n) and abs(mae - best[h]) < 1e-9:
                mtxt = "\\textbf{" + mtxt + "}"
            cells += [mtxt, f(rmse), ("0.00" if abs(bias) < 0.005 else f"{bias:+.2f}")]
        lines.append(n + " & " + " & ".join(cells) + " \\\\")
    write(fname, "\n".join(lines) + "\n")

forecast_table("air_quality", "CO(GT)", "aq_forecast.tex")
forecast_table("jena_climate", "T (degC)", "jena_forecast.tex")

# ------------------------------------------------------------------ origines communes
def common_table(tag, fname):
    d = pd.read_csv(R + f"{tag}_common_origins_v31.csv")
    n = int(d.n_common.iloc[0])
    lines = []
    sel = ["Persistance", "RefJournaliere", "GRU (ens.)", "Transformer (ens.)", "Transformer_MT (ens.)"]
    vals = {m: [d[(d.model == m) & (d.horizon == h)].MAE_common.iloc[0] for h in [1, 6, 24]] for m in sel}
    cols = list(zip(*[vals[m] for m in sel]))
    bold = {h: min(cols[i]) for i, h in enumerate([1, 6, 24])}
    for m in sel:
        name = NAMES.get(m.replace(" (ens.)", ""), m).replace("Transformer multitâche", "Transformer multitâche") + (" (ensemble)" if "ens." in m else "")
        cells = [("\\textbf{%s}" % f(v)) if abs(v - bold[h]) < 1e-12 else f(v) for v, h in zip(vals[m], [1, 6, 24])]
        mono = "oui" if vals[m][0] <= vals[m][1] <= vals[m][2] else "non"
        lines.append(name + " & " + " & ".join(cells) + f" & {mono} \\\\")
    write(fname, "\n".join(lines) + "\n")
    return n

n_common_aq = common_table("air_quality", "aq_common.tex")

# ------------------------------------------------------------------ Diebold-Mariano
def dm_table(tag, fname):
    d = pd.read_csv(R + f"{tag}_diebold_mariano_v31.csv")
    lab = lambda s: s.replace(" (ens.)", "").replace("RefJournaliere", "Réf. journalière").replace("Transformer", "Transformer")
    verdict = {"A meilleur": "A meilleur", "B meilleur": "B meilleur", "non significatif": "non significatif"}
    lines = []
    for _, r in d.iterrows():
        if r.B == "Persistance" and r.horizon == 24:
            continue      # identique à la référence journalière à +24 h
        p = "$<$ 0.001" if r.p_value < 0.001 else f(r.p_value, 3)
        lines.append(f"+{int(r.horizon)} h & {lab(r.A)} & {lab(r.B)} & {f(r.MAE_A)} & {f(r.MAE_B)} & {r.DM:+.2f} & {p} & {verdict[r.verdict]} \\\\")
    write(fname, "\n".join(lines) + "\n")

dm_table("air_quality", "aq_dm.tex")
dm_table("jena_climate", "jena_dm.tex")

# ------------------------------------------------------------------ pics
d = pd.read_csv(R + "air_quality_peak_errors_v31.csv")
lines = []
for m in ["Persistance", "RefJournaliere", "GRU (ens.)", "Transformer (ens.)", "Transformer_MT (ens.)"]:
    r = d[d.model == m].iloc[0]
    name = NAMES.get(m.replace(" (ens.)", ""), m) + (" (ensemble)" if "ens." in m else "")
    lines.append(f"{name} & {int(r.n_peaks)} & {f(r.MAE_global)} & {f(r.MAE_peaks)} & {r.Bias_peaks:+.3f} \\\\")
write("aq_peaks.tex", "\n".join(lines) + "\n")

# ------------------------------------------------------------------ alertes (seuils calibrés)
def alerts_table(tag, fname, n_hours_label=True):
    d = pd.read_csv(R + f"{tag}_ablation_alerts_v31.csv")
    sel = [("Persistance", "Seuil brut (P90)", "Persistance, seuil P90"),
           ("Persistance", "Seuil calibré (Val)", "Persistance, seuil calibré"),
           ("RefJournaliere", "Seuil brut (P90)", "Réf. journalière, seuil P90"),
           ("RefJournaliere", "Seuil calibré (Val)", "Réf. journalière, seuil calibré"),
           ("GRU (ens.)", "Seuil brut (P90)", "GRU (ens.), seuil P90"),
           ("GRU (ens.)", "Seuil calibré (Val)", "GRU (ens.), seuil calibré"),
           ("Transformer (ens.)", "Seuil brut (P90)", "Transformer (ens.), seuil P90"),
           ("Transformer (ens.)", "Seuil calibré (Val)", "Transformer (ens.), seuil calibré"),
           ("Transformer_MT (ens.)", "Seuil calibré (Val)", "Multitâche (ens.), prévision calibrée"),
           ("Transformer_MT (ens.)", "Tête binaire calibrée (Val)", "Multitâche (ens.), tête calibrée"),
           ("Transformer_MT (ens.)", "Tête binaire (p>0.5)", "Multitâche (ens.), tête $p>0{,}5$"),
           ("JamaisAlerte", "Règle triviale (0)", "Règle « jamais d'alerte »")]
    lines = []
    for m, rule, lab in sel:
        r = d[(d.model == m) & (d["rule"] == rule)].iloc[0]
        lines.append(f"{lab} & {int(r.tp)} & {int(r.fp)} & {f(r.precision)} & {f(r.recall)} & {f(r.f1)} & {f(r.ap)} & {f(r.auc)} & "
                     f"{100 * r.fpr_test:.1f} & {f(r.fa_per_h)} & {f(r.accuracy)} \\\\")
        if rule == "Seuil calibré (Val)" and m in ["RefJournaliere", "Transformer (ens.)"]:
            lines.append("\\hline")
    write(fname, "\n".join(lines) + "\n")
    return d

al_aq = alerts_table("air_quality", "aq_alerts.tex")
al_j = alerts_table("jena_climate", "jena_alerts.tex")

# variabilité entre graines (seuil calibré)
d = al_aq
lines = []
for m, lab in [("GRU", "GRU"), ("Transformer", "Transformer"), ("Transformer_MT", "Multitâche (prévision)")]:
    s = d[(d.model == m) & (d["rule"] == "Seuil calibré (Val)")]
    lines.append(f"{lab} & {pm(s.ap.mean(), s.ap.std())} & {pm(s.recall.mean(), s.recall.std())} & {pm(s.precision.mean(), s.precision.std())} & "
                 f"{pm(100 * s.fpr_test.mean(), 100 * s.fpr_test.std(), 1)} & {pm(s.recall_at_2pct_fpr_diag.mean(), s.recall_at_2pct_fpr_diag.std())} \\\\")
s = d[(d.model == "Transformer_MT") & (d["rule"] == "Tête binaire calibrée (Val)")]
lines.append(f"Multitâche (tête binaire) & {pm(s.ap.mean(), s.ap.std())} & {pm(s.recall.mean(), s.recall.std())} & {pm(s.precision.mean(), s.precision.std())} & "
             f"{pm(100 * s.fpr_test.mean(), 100 * s.fpr_test.std(), 1)} & {pm(s.recall_at_2pct_fpr_diag.mean(), s.recall_at_2pct_fpr_diag.std())} \\\\")
r = d[(d.model == "RefJournaliere") & (d["rule"] == "Seuil calibré (Val)")].iloc[0]
lines.insert(0, f"Réf. journalière & {f(r.ap)} & {f(r.recall)} & {f(r.precision)} & {100 * r.fpr_test:.1f} & {f(r.recall_at_2pct_fpr_diag)} \\\\")
write("aq_alerts_seeds.tex", "\n".join(lines) + "\n")

# ------------------------------------------------------------------ épisodes
def events_table(tag, fname):
    d = pd.read_csv(R + f"{tag}_events_v31.csv")
    lines = []
    for _, r in d.iterrows():
        lab = (r.detecteur.replace("RefJournaliere", "Réf. journalière").replace("Transformer_MT tête binaire (ens.)", "Multitâche, tête binaire (ens.)"))
        lines.append(f"{lab} & {int(r.episodes_anticipes)} / {int(r.n_episodes)} & {100 * r.rappel_episodes:.0f} \\% & {f(r.avance_moyenne_h, 1)} & "
                     f"{int(r.series_fausses_alertes)} & {f(r.fausses_alertes_par_jour, 2)} \\\\")
    write(fname, "\n".join(lines) + "\n")

events_table("air_quality", "aq_events.tex")
events_table("jena_climate", "jena_events.tex")

# ------------------------------------------------------------------ probabilité issue de la prévision
d = pd.read_csv(R + "probability_from_forecast_v31.csv")
lines = []
for ds in ["Air Quality", "Jena Climate"]:
    sub = d[d.dataset == ds]
    first = True
    for _, r in sub.iterrows():
        src = "prévision" if "prévision" in r.source else "tête binaire"
        mname = {"gru": "GRU", "transformer": "Transformer", "transformer_mt": "Multitâche"}[r.model]
        lead = f"\\multirow{{{len(sub)}}}{{*}}{{{ds}}}" if first else ""
        first = False
        lines.append(f"{lead} & {mname} & {src} & {f(r.ap)} & {f(r.brier)} & {f(r.bss, 2)} & {f(r.precision)} & {f(r.recall)} & "
                     f"{100 * r.fpr_test:.1f} & {int(r.episodes_anticipes)} / {int(r.n_episodes)} & {f(r.fausses_alertes_par_jour, 2)} \\\\")
    lines.append("\\hline")
write("proba.tex", "\n".join(lines[:-1]) + "\n")

# ------------------------------------------------------------------ intervalles conformes
lines = []
for tag, ds, unit in [("air_quality", "Air Quality", "mg/m$^3$"), ("jena_climate", "Jena Climate", "°C")]:
    c = pd.read_csv(R + f"{tag}_conformal_v31.csv")
    for _, r in c.iterrows():
        lines.append(f"{ds} & {r.model.replace(' (ens.)', ' (ens.)')} & +{int(r.horizon)} h & {f(r.q, 2)} {unit} & {f(r.largeur, 2)} & {100 * r.couverture_test:.1f} \\% \\\\")
    lines.append("\\hline")
write("conformal.tex", "\n".join(lines[:-1]) + "\n")

# ------------------------------------------------------------------ tests chronologiques successifs
w = pd.read_csv(R + "air_quality_walkforward_v31.csv")
lines = []
for fold, g in w.groupby("fold"):
    per = g.test_period.iloc[0].replace("->", " → ")
    thr = g.thr_p90.iloc[0]
    order = ["Persistance", "RefJournaliere", "GRU", "Transformer", "Transformer_MT"]
    first = True
    best = g.groupby("model").mae_6h.mean().min()
    for m in order:
        s = g[g.model == m]
        lab = {"Persistance": "Persistance", "RefJournaliere": "Réf. journalière", "GRU": "GRU", "Transformer": "Transformer",
               "Transformer_MT": "Multitâche (tête)"}[m]
        mae = pm(s.mae_6h.mean(), s.mae_6h.std() if len(s) > 1 else np.nan)
        if abs(s.mae_6h.mean() - best) < 1e-12:
            mae = "\\textbf{" + mae + "}"
        lead = f"\\multirow{{5}}{{*}}{{\\shortstack[l]{{Pli {fold}\\\\{per}\\\\P90 = {thr:.2f}}}}}" if first else ""
        first = False
        lines.append(f"{lead} & {lab} & {mae} & {f(s.ap.mean())} & {f(s.recall.mean())} & {f(s.precision.mean())} & {100 * s.fpr_test.mean():.1f} \\\\")
    lines.append("\\hline")
write("walkforward.tex", "\n".join(lines[:-1]) + "\n")

# ------------------------------------------------------------------ ablation
a = pd.read_csv(R + "air_quality_feature_ablation_v31.csv")
lines = []
for v in list(dict.fromkeys(a.variante)):
    for m in ["GRU", "Transformer"]:
        s = a[(a.variante == v) & (a.model == m)]
        lab = v.replace("V2 : sans masque ni calendrier, perte uniforme", "Base V2 : ni masque ni\\\\calendrier, perte uniforme").replace("+ perte pondérée = V3", "+ perte pondérée\\\\(= V3)").replace("+ ancrage = V3.1 complet", "+ ancrage\\\\(= V3.1 complet)")
        lead = f"\\multirow{{2}}{{*}}{{\\shortstack[l]{{{lab}}}}}" if m == "GRU" else ""
        lines.append(f"{lead} & {m} & {int(s.F_in.iloc[0])} & {pm(s.MAE_1h.mean(), s.MAE_1h.std())} & {pm(s.MAE_6h.mean(), s.MAE_6h.std())} & "
                     f"{pm(s.MAE_24h.mean(), s.MAE_24h.std())} & {f(s.AP_6h.mean())} \\\\")
    lines.append("\\hline")
write("ablation.tex", "\n".join(lines[:-1]) + "\n")

# ------------------------------------------------------------------ importance
p = pd.read_csv(R + "air_quality_permutation_importance_v31.csv")
lines = [f"{r.groupe.replace('calendrier', 'Calendrier (heure, jour)')} & {r.hausse_MAE:+.3f} & {f(r['std'])} \\\\" for _, r in p.iterrows()]
write("importance.tex", "\n".join(lines) + "\n")

# ------------------------------------------------------------------ anomalies simulées
lines = []
for tag, ds in [("air_quality", "Air Quality"), ("jena_climate", "Jena Climate")]:
    an = pd.read_csv(R + f"{tag}_anomaly_multi_v31.csv")
    g = an.groupby(["amplitude_sigma_res", "duration_h", "detector"]).agg(f1=("f1", "mean"), rc=("recall", "mean"), fa=("false_alerts", "mean"),
                                                                          n=("n_anomalies", "first")).reset_index()
    first = True
    keys = list(g.groupby(["amplitude_sigma_res", "duration_h"]).groups.keys())
    for amp, dur in keys:
        s = g[(g.amplitude_sigma_res == amp) & (g.duration_h == dur)].set_index("detector")
        lead = f"\\multirow{{{len(keys)}}}{{*}}{{{ds}}}" if first else ""
        first = False
        cells = []
        for det in ["Persistance", "GRU", "Transformer"]:
            cells += [f(s.loc[det, "f1"]), f(s.loc[det, "rc"]), f"{s.loc[det, 'fa']:.0f}"]
        lines.append(f"{lead} & {amp:.0f}$\\sigma$ & {dur} h & {int(s['n'].iloc[0])} & " + " & ".join(cells) + " \\\\")
    lines.append("\\hline")
write("anomalies.tex", "\n".join(lines[:-1]) + "\n")

# ------------------------------------------------------------------ coût
lines = []
for tag, ds in [("air_quality", "Air Quality"), ("jena_climate", "Jena Climate")]:
    c = pd.read_csv(R + f"{tag}_cost_v31.csv")
    first = True
    for m in ["GRU", "Transformer", "Transformer_MT"]:
        s = c[c.model == m]
        lead = f"\\multirow{{3}}{{*}}{{{ds}}}" if first else ""
        first = False
        lines.append(f"{lead} & {NAMES[m]} & {int(s.window.iloc[0])} & {int(s.params.iloc[0]):,} & {s.epochs_run.mean():.0f} ({s.best_epoch.mean():.0f}) & "
                     f"{int(s.converged.sum())}/3 & {s.train_time_s.mean():.1f} & {pm(s.latency_single_ms.mean(), s.latency_single_ms.std(), 2)} & "
                     f"{1000 * s.latency_batch_ms.mean():.0f} \\\\".replace(",", "\\,"))
    lines.append("\\hline")
write("cost.tex", "\n".join(lines[:-1]) + "\n")

# ------------------------------------------------------------------ réglage (annexe)
lines = []
for tag, ds in [("air_quality", "Air Quality"), ("jena_climate", "Jena Climate")]:
    t = pd.read_csv(R + f"{tag}_tuning_v31.csv")
    best = json.load(open(R + f"{tag}_retained_configs_v31.json"))["best_cfg"]
    for m in ["GRU", "Transformer"]:
        s = t[t.model == m]
        bmin = s.val_mae_target.min()
        for _, r in s.iterrows():
            if m == "GRU":
                cfg = f"{int(r.units)} unités, {int(r.num_layers)} couche{'s' if r.num_layers > 1 else ''}"
            else:
                cfg = f"$d$={int(r.d_model)}, {int(r.heads)} têtes, {int(r.num_blocks)} bloc{'s' if r.num_blocks > 1 else ''}"
            lr = "$10^{-3}$" if abs(r.lr - 1e-3) < 1e-9 else "$3\\times10^{-4}$"
            val = f(r.val_mae_target, 4)
            row = f"{ds} & {m} & {int(r.trial)} & {int(r.window)} & {cfg} & {r.dropout:.1f} & {lr} & {int(r.params):,} & {int(r.epochs_run)} ({int(r.best_epoch)}) & {'oui' if r.converged else 'non'} & {val} \\\\".replace(",", "\\,")
            if abs(r.val_mae_target - bmin) < 1e-12:
                row = "\\rowcolor{retenu} " + row
            lines.append(row)
        lines.append("\\hline")
write("tuning.tex", "\n".join(lines[:-1]) + "\n")

# résumé du réglage
lines = []
for tag, ds in [("air_quality", "Air Quality"), ("jena_climate", "Jena Climate")]:
    t = pd.read_csv(R + f"{tag}_tuning_v31.csv")
    best = json.load(open(R + f"{tag}_retained_configs_v31.json"))
    for m in ["GRU", "Transformer"]:
        s = t[t.model == m]
        c = best["best_cfg"][m]
        if m == "GRU":
            cfg = f"$W$={c['window']}, {c['units']} unités, {c['num_layers']} couche, dropout {c['dropout']}"
        else:
            cfg = f"$W$={c['window']}, $d_{{model}}$={c['d_model']}, {c['heads']} têtes, {c['num_blocks']} bloc, dropout {c['dropout']}"
        lr = "$10^{-3}$" if abs(c["lr"] - 1e-3) < 1e-9 else "$3\\times10^{-4}$"
        lines.append(f"{ds} & {m} & {len(s)} & {best['tune_epochs']} & {100 * s.converged.mean():.0f} \\% & {cfg}, lr {lr} & {f(s.val_mae_target.min(), 4)} \\\\")
write("tuning_summary.tex", "\n".join(lines) + "\n")

# ------------------------------------------------------------------ chiffres pour le texte
nums = {}
fa = pd.read_csv(R + "air_quality_forecast_all_v31.csv"); fa = fa[fa.variable == "CO(GT)"]
for m in ["GRU (ens.)", "Transformer (ens.)", "Transformer_MT (ens.)", "Persistance", "RefJournaliere"]:
    for h in [1, 6, 24]:
        nums[f"aq_{m}_{h}"] = round(float(fa[(fa.model == m) & (fa.horizon == h)].MAE.iloc[0]), 3)
json.dump(nums, open(OUT + "nums.json", "w"), indent=1, ensure_ascii=False)
print("ok", n_common_aq)
