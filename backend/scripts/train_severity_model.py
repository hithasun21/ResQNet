# -*- coding: utf-8 -*-
"""
train_severity_model.py
Offline script. Trains a RandomForest severity classifier on DisasterScope data.
Run from project root: python backend/scripts/train_severity_model.py

Output:
  backend/models/severity_model.joblib   -- trained model bundle
  backend/models/severity_model_meta.json -- evaluation report
"""

import json, os, sys
import numpy as np
import pandas as pd
from sklearn.ensemble import RandomForestClassifier
from sklearn.preprocessing import OrdinalEncoder, LabelEncoder
from sklearn.metrics import classification_report, accuracy_score
import joblib

SCRIPT_DIR   = os.path.dirname(os.path.abspath(__file__))
PROJECT_ROOT = os.path.abspath(os.path.join(SCRIPT_DIR, "..", ".."))
RAW_CSV  = os.path.join(PROJECT_ROOT, "data", "raw", "disasterscope",
                        "drone_disaster_area_identification_dataset.csv")
OUT_MODEL = os.path.abspath(os.path.join(SCRIPT_DIR, "..", "models", "severity_model.joblib"))
OUT_META  = os.path.abspath(os.path.join(SCRIPT_DIR, "..", "models", "severity_model_meta.json"))

# ---------------------------------------------------------------------------
# Load
# ---------------------------------------------------------------------------
print(f"Reading: {RAW_CSV}")
if not os.path.exists(RAW_CSV):
    print(f"ERROR: File not found: {RAW_CSV}")
    sys.exit(1)

df = pd.read_csv(RAW_CSV, encoding="utf-8")
print(f"  Rows: {len(df)}  Columns: {len(df.columns)}")

# ---------------------------------------------------------------------------
# Chronological sort and timestamp range extraction
# ---------------------------------------------------------------------------
df = df.sort_values("timestamp").reset_index(drop=True)

n = len(df)
train_end = int(n * 0.71)   # 71% train (~2018-2022)
val_end   = int(n * 0.85)   # 14% val (~2023)

train_ts_range = [str(df["timestamp"].iloc[0]), str(df["timestamp"].iloc[train_end - 1])]
val_ts_range   = [str(df["timestamp"].iloc[train_end]), str(df["timestamp"].iloc[val_end - 1])]
test_ts_range  = [str(df["timestamp"].iloc[val_end]), str(df["timestamp"].iloc[-1])]

print(f"  Train timestamp range: {train_ts_range[0]} to {train_ts_range[1]} ({train_end} samples)")
print(f"  Val timestamp range:   {val_ts_range[0]} to {val_ts_range[1]} ({val_end - train_end} samples)")
print(f"  Test timestamp range:  {test_ts_range[0]} to {test_ts_range[1]} ({n - val_end} samples)")

# ---------------------------------------------------------------------------
# Drop timestamp from features (sequential index, MUST NOT be an ML feature)
# ---------------------------------------------------------------------------
df = df.drop(columns=["timestamp"])

# ---------------------------------------------------------------------------
# Labels (MUST NOT be used as input features)
# ---------------------------------------------------------------------------
LABEL_SEVERITY  = "disaster_severity_level"    # Low / Medium / High
LABEL_ACTION    = "immediate_action_required"   # Yes / No
LABEL_SURVIVOR  = "survivor_presence_likelihood"# High / Low

label_cols = [LABEL_SEVERITY, LABEL_ACTION, LABEL_SURVIVOR]
y_severity = df[LABEL_SEVERITY].copy()
y_action   = df[LABEL_ACTION].copy()
y_survivor = df[LABEL_SURVIVOR].copy()
X = df.drop(columns=label_cols).copy()

# ---------------------------------------------------------------------------
# Ordinal encode ordered categoricals
# ---------------------------------------------------------------------------
ORDINAL_COLS = {
    "building_damage_level":  ["Undamaged", "Minor", "Moderate", "Severe", "Destroyed"],
    "road_condition":          ["Intact", "Damaged", "Obstructed", "Blocked"],
    "infrastructure_status":   ["Intact", "Damaged", "Severely Damaged"],
}
ordinal_encoders = {}
for col, categories in ORDINAL_COLS.items():
    enc = OrdinalEncoder(categories=[categories])
    X[col] = enc.fit_transform(X[[col]])
    ordinal_encoders[col] = enc

# One-hot encode affected_area_type
X = pd.get_dummies(X, columns=["affected_area_type"], drop_first=False)
print(f"  Feature columns after encoding: {list(X.columns)}")
feature_cols = list(X.columns)

# ---------------------------------------------------------------------------
# Temporal split — strictly chronological (train 71%, val 14%, test 14%)
# ---------------------------------------------------------------------------
X_train, X_val, X_test = X.iloc[:train_end], X.iloc[train_end:val_end], X.iloc[val_end:]

# Label encode targets
le_sev = LabelEncoder(); le_act = LabelEncoder(); le_sur = LabelEncoder()
y_sev_tr = le_sev.fit_transform(y_severity.iloc[:train_end])
y_sev_va = le_sev.transform(y_severity.iloc[train_end:val_end])
y_sev_te = le_sev.transform(y_severity.iloc[val_end:])

y_act_tr = le_act.fit_transform(y_action.iloc[:train_end])
y_act_va = le_act.transform(y_action.iloc[train_end:val_end])
y_act_te = le_act.transform(y_action.iloc[val_end:])

y_sur_tr = le_sur.fit_transform(y_survivor.iloc[:train_end])
y_sur_va = le_sur.transform(y_survivor.iloc[train_end:val_end])
y_sur_te = le_sur.transform(y_survivor.iloc[val_end:])

print(f"  Train: {len(X_train)}  Val: {len(X_val)}  Test: {len(X_test)}")

# ---------------------------------------------------------------------------
# Train three independent RandomForest classifiers (one per label head)
# ---------------------------------------------------------------------------
RF_PARAMS = dict(n_estimators=100, max_depth=12, min_samples_leaf=5,
                 random_state=42, n_jobs=-1)

print("Training classifier 1/3: disaster_severity_level ...")
clf_sev = RandomForestClassifier(**RF_PARAMS)
clf_sev.fit(X_train, y_sev_tr)

print("Training classifier 2/3: immediate_action_required ...")
clf_act = RandomForestClassifier(**RF_PARAMS)
clf_act.fit(X_train, y_act_tr)

print("Training classifier 3/3: survivor_presence_likelihood ...")
clf_sur = RandomForestClassifier(**RF_PARAMS)
clf_sur.fit(X_train, y_sur_tr)

# ---------------------------------------------------------------------------
# Evaluate on test set
# ---------------------------------------------------------------------------
def evaluate(clf, le, X_te, y_te, label_name):
    preds = clf.predict(X_te)
    acc = accuracy_score(y_te, preds)
    report = classification_report(y_te, preds, target_names=le.classes_, output_dict=True)
    print(f"\n  [{label_name}] Test accuracy: {acc:.4f}")
    print(classification_report(y_te, preds, target_names=le.classes_))
    return acc, report

print("\n=== TEST SET EVALUATION ===")
acc_sev, rep_sev = evaluate(clf_sev, le_sev, X_test, y_sev_te, LABEL_SEVERITY)
acc_act, rep_act = evaluate(clf_act, le_act, X_test, y_act_te, LABEL_ACTION)
acc_sur, rep_sur = evaluate(clf_sur, le_sur, X_test, y_sur_te, LABEL_SURVIVOR)

# Feature importances (severity model)
importances = clf_sev.feature_importances_
feat_imp = sorted(zip(feature_cols, importances), key=lambda x: x[1], reverse=True)[:10]
print("\n  Top 10 features (severity model):")
for feat, imp in feat_imp:
    print(f"    {feat}: {imp:.4f}")

# ---------------------------------------------------------------------------
# Bundle and save model
# ---------------------------------------------------------------------------
bundle = {
    "clf_severity":       clf_sev,
    "clf_action":         clf_act,
    "clf_survivor":       clf_sur,
    "le_severity":        le_sev,
    "le_action":          le_act,
    "le_survivor":        le_sur,
    "ordinal_encoders":   ordinal_encoders,
    "feature_cols":       feature_cols,
    "ordinal_col_order":  list(ORDINAL_COLS.keys()),
    "area_type_dummies":  [c for c in feature_cols if c.startswith("affected_area_type_")],
}

os.makedirs(os.path.dirname(OUT_MODEL), exist_ok=True)
joblib.dump(bundle, OUT_MODEL)
print(f"\nSaved model: {OUT_MODEL}")

# Metadata / evaluation report
meta = {
    "dataset": "DisasterScope (drone_disaster_area_identification_dataset.csv)",
    "note": (
        "Dataset is synthetically generated. Accuracy figures are measured on synthetic labels. "
        "DO NOT report these as real-world field-validated accuracy. "
        "Outputs are labelled 'modelled estimate' in the API."
    ),
    "inference_distribution_mismatch": (
        "DisasterScope training data contains continuous, sensor-rich drone observations "
        "(varying temperature, humidity, wind speed, air quality index, water level, vegetation cover). "
        "In contrast, runtime SOS inference derives several environmental features from deterministic "
        "disaster-type defaults and heuristic mappings from SOS priority, voice detection, and hop count. "
        "The model operates in a constrained subspace of the training feature distribution at inference time."
    ),
    "field_validation_status": "NOT field-validated. Modelled estimate / advisory only.",
    "split_strategy": "strictly chronological temporal split — train 71%, val 14%, test 14%",
    "train_timestamp_range": train_ts_range,
    "val_timestamp_range": val_ts_range,
    "test_timestamp_range": test_ts_range,
    "model": "RandomForestClassifier(n_estimators=100, max_depth=12)",
    "feature_cols": feature_cols,
    "results": {
        LABEL_SEVERITY:  {"test_accuracy": round(acc_sev, 4)},
        LABEL_ACTION:    {"test_accuracy": round(acc_act, 4)},
        LABEL_SURVIVOR:  {"test_accuracy": round(acc_sur, 4)},
    },
    "top_features_severity": [{"feature": f, "importance": round(float(i), 4)} for f, i in feat_imp],
}

with open(OUT_META, "w", encoding="utf-8") as f:
    json.dump(meta, f, indent=2)
print(f"Saved metadata: {OUT_META}")
print("\nDone.")
