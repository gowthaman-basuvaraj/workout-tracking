# Uncomplicated data

Plain CSV, written by the Uncomplicated Android app. Safe to sync with Syncthing, Dropbox,
Nextcloud or anything else that syncs files, and safe to read with pandas / R / Excel.

## Files

| File                   | Contents                                                  |
|------------------------|-----------------------------------------------------------|
| `strength-YYYY-MM.csv` | One row per **set**, for that calendar month               |
| `cardio-YYYY-MM.csv`   | One row per **cardio session**, for that calendar month     |
| `food-YYYY-MM.csv`     | One row per **food/drink logged**, for that calendar month |
| `exercises.csv`        | The exercise catalog that drives the app's autocomplete    |
| `foods.csv`            | The food catalog: each item's usual purpose, rating, focus |
| `sleep-YYYY-MM.csv`    | One row per **night**, for that calendar month             |
| `stress-YYYY-MM.csv`   | One row per **stress event**                               |
| `stress.csv`           | The stress catalog, with each item's usual direction       |
| `settings.csv`         | A read-only copy of the app's settings (see below)         |

Data is split by month so that logging a workout only ever rewrites the current month's
file. That keeps sync conflicts small and localised.

## strength-YYYY-MM.csv

| Column       | Type   | Notes                                                              |
|--------------|--------|--------------------------------------------------------------------|
| `id`         | string | Stable row id                                                      |
| `date`       | date   | `YYYY-MM-DD`, the day the work was done                            |
| `exercise`   | string | Free text, matched case-insensitively by the app                   |
| `set_no`     | int    | 1-based set number within that exercise on that day                |
| `reps`       | int    | Repetitions                                                        |
| `weight`     | float  | **Added** load. `0` for a pure bodyweight set                      |
| `unit`       | string | `kg` or `lb` — recorded per row, exactly as entered                |
| `bodyweight` | bool   | `true` when the movement carries bodyweight (pull-ups, dips, ...)  |
| `equipment`  | string | What the load was on — see below                                   |
| `notes`      | string | Free text, newlines stripped                                       |
| `logged_at`  | int    | Unix epoch millis when the row was saved                           |

A weighted pull-up is `bodyweight=true` with `weight=10`. A barbell squat is
`bodyweight=false` with `weight=100`. A plain push-up is `bodyweight=true`, `weight=0`.

`equipment` is one of `BARBELL`, `DUMBBELL`, `CABLE`, `MACHINE`, `SMITH`, `KETTLEBELL`,
`BAND`, `BODYWEIGHT` or `OTHER`. It decides the step this exercise goes up in — a cable
stack that only moves in 5s should never be asked for 2.5 — and the steps themselves are
in `settings.csv`.

`BODYWEIGHT` and the `bodyweight` column mean the same thing from different ends, and the
app keeps them in step. Rows written before this column existed have no `equipment`: they
read as `BODYWEIGHT` if `bodyweight` is true and `OTHER` otherwise, which is honest about
what was never asked rather than guessing at a bar.

## cardio-YYYY-MM.csv

| Column         | Type   | Notes                                   |
|----------------|--------|-----------------------------------------|
| `id`           | string | Stable row id                           |
| `date`         | date   | `YYYY-MM-DD`                            |
| `activity`     | string | Free text, e.g. `Run`, `Cycling`        |
| `duration_sec` | int    | Session duration in seconds             |
| `distance`     | float  | `0` when distance was not tracked       |
| `dist_unit`    | string | `km` or `mi`                            |
| `notes`        | string | Free text                               |
| `logged_at`    | int    | Unix epoch millis                       |

## food-YYYY-MM.csv

A log of *what* and *how*, deliberately not of calories or nutrients.

| Column      | Type   | Notes                                                        |
|-------------|--------|--------------------------------------------------------------|
| `id`        | string | Stable row id                                                |
| `date`      | date   | `YYYY-MM-DD`                                                 |
| `item`      | string | Free text, matched case-insensitively by the app             |
| `purpose`   | string | `BREAKFAST`, `LUNCH`, `DINNER`, `SNACK` or `DRINK`           |
| `scale`     | int    | `1` healthy, `2` everyday, `3` indulgent — the logger's call |
| `tags`      | string | Pipe-joined, any of `PLANTS`, `EGG`, `DAIRY`, `MEAT`. May be empty |
| `focus`     | string | `PROTEIN`, `CARBS`, `FATS`, `FIBRE`, `BALANCED` or `JUNK`    |
| `qty`       | int    | Occurrences, not portions. Two coffees at once is `2`        |
| `notes`     | string | Free text                                                    |
| `logged_at` | int    | Unix epoch millis when saved — a usable proxy for time of day|

`focus` is one answer, not a breakdown: what the item was mostly for. Dal is protein and
fibre and carbohydrate, and saying so in percentages would be the nutrition tracking this
log does not do; `BALANCED` is the answer for a plate rather than an item, and the default.
`JUNK` is the answer for food that was not eaten for any of the other five, and it is
independent of `scale` — a fast-food salad can be `JUNK` and `1` (healthy) at once.
`tags` are what was in it, `focus` is what it was for — a paneer roll is `DAIRY|PLANTS`
eaten for `PROTEIN`. Rows written before the column existed read as `BALANCED`.

There are no calorie, macro or portion columns, and none are planned. The question this
log answers is "how am I eating", not "how much".

## foods.csv

| Column       | Type   | Notes                                       |
|--------------|--------|---------------------------------------------|
| `name`       | string | Display name                                |
| `purpose`    | string | Remembered default, from the latest entry   |
| `scale`      | int    | Remembered default, from the latest entry   |
| `tags`       | string | Remembered default, from the latest entry   |
| `focus`      | string | Remembered default, from the latest entry   |
| `created_at` | int    | Unix epoch millis of first use              |
| `last_used`  | date   | Most recent day it appears in a log         |
| `uses`       | int    | Total quantity logged                       |

Like `exercises.csv`, this is a rebuilt index — deleting it loses nothing.

## sleep-YYYY-MM.csv

| Column         | Type   | Notes                                                 |
|----------------|--------|-------------------------------------------------------|
| `id`           | string | Stable row id                                         |
| `date`         | date   | The **wake** date — see below                         |
| `duration_min` | int    | Minutes slept                                         |
| `quality`      | int    | `1` poor, `2` ok, `3` good — the sleeper's own read   |
| `notes`        | string | Free text                                             |
| `logged_at`    | int    | Unix epoch millis                                     |

**A night is filed under the morning you woke up.** A night running from Monday 23:30 to
Tuesday 07:00 has `date=Tuesday`. This is the convention sleep trackers use, and it makes
"I slept badly, so today was rough" line up on one row.

At most one row per date: logging again replaces it, because a night is an attribute of a
day rather than an event that can happen twice.

There is no sleep score, and none is planned.

## stress-YYYY-MM.csv

| Column      | Type   | Notes                                                |
|-------------|--------|------------------------------------------------------|
| `id`        | string | Stable row id                                        |
| `date`      | date   | `YYYY-MM-DD`                                         |
| `label`     | string | Free text, matched case-insensitively by the app     |
| `direction` | string | `ENHANCER` (wound you up) or `BUSTER` (wound you down)|
| `weight`    | int    | `1` minor, `2` notable, `3` major                    |
| `notes`     | string | Free text                                            |
| `logged_at` | int    | Unix epoch millis                                    |

`weight` exists so a snapped shoelace and a bad diagnosis are not both "one enhancer".

Note that enhancer and buster counts are **not** comparable as a ratio: you log stressors
when you are least able to log anything, and busters when calm. The app reports counts and
never divides one by the other, and neither should any analysis of this data.

## stress.csv

| Column       | Type   | Notes                                     |
|--------------|--------|-------------------------------------------|
| `name`       | string | Display name                              |
| `direction`  | string | Remembered default, from the latest entry |
| `weight`     | int    | Remembered default, from the latest entry |
| `created_at` | int    | Unix epoch millis of first use            |
| `last_used`  | date   | Most recent day it appears                |
| `uses`       | int    | Events logged                             |

Rebuilt from the logs, so deleting it loses nothing.

## exercises.csv

| Column       | Type   | Notes                                |
|--------------|--------|--------------------------------------|
| `name`       | string | Display name                         |
| `type`       | string | `STRENGTH` or `CARDIO`               |
| `equipment`  | string | Remembered default, from the latest set |
| `created_at` | int    | Unix epoch millis of first use       |
| `last_used`  | date   | Most recent day it appears in a log  |
| `uses`       | int    | Number of sets / sessions logged     |

This file is a convenience index — it is rebuilt from the log files on every app start,
so deleting it loses nothing.

`README.md` and `analyze.py` are generated and kept up to date by the app — if you change
the app and it ships newer copies, these get rewritten. Keep your own analysis in a
separate file so it is never overwritten.

## settings.csv

A copy of the app's settings, so desktop tools can agree with the app about units and the
overload window instead of guessing.

**This file is read-only.** The app owns these values and rewrites the whole file whenever
any setting changes, so anything you edit here will be overwritten without warning. Change
settings in the app.

| Column  | Notes                        |
|---------|------------------------------|
| `key`   | Setting name                 |
| `value` | Its value                    |

| Key                      | Meaning                                              |
|--------------------------|------------------------------------------------------|
| `overload_period_days`   | 7, 15 or 30 — how often an overload is proposed       |
| `weight_unit`            | `kg` or `lb`                                          |
| `distance_unit`          | `km` or `mi`                                          |
| `increment_<equipment>`  | Step for that equipment, in `weight_unit` — nine of them |
| `rep_min` / `rep_max`    | The double-progression rep window                     |
| `bodyweight_rep_ceiling` | Reps past which bodyweight moves get added load       |
| `user_bodyweight_kg`     | Optional; `0` when unset                              |
| `dashboard_period`       | `WEEK`, `MONTH`, `QUARTER` or `YEAR`                  |

There is one `increment_` key per equipment — `increment_barbell`, `increment_cable` and
so on — and the file lists all of them, including the ones still at their default. It
replaces the older single `weight_increment`, which had to be wrong for something: a
dumbbell rack and a cable stack cannot share a number. A file that still carries
`weight_increment` is read as "this applies to everything", unless it is the old default
of 2.5, which is read as nobody having said anything.

The first row has the key `_note` and restates the warning, so it is visible on opening
the file. Unknown keys are ignored, and anything missing falls back to a default.

## Quick start on a laptop

```bash
pip install pandas
python analyze.py                          # overall summary
python analyze.py --exercise "Bench Press" # one lift's full history
python analyze.py --sleep                 # nights, coverage and the quality mix
python analyze.py --stress                # what came up, and what you reached for
```

Or straight into pandas:

```python
import glob, pandas as pd

# How often did each thing come up this year?
food = pd.concat([pd.read_csv(f) for f in glob.glob("food-*.csv")], ignore_index=True)
print(food.groupby("item")["qty"].sum().sort_values(ascending=False).head(20))
print(food.groupby("purpose")["qty"].sum())

sets = pd.concat([pd.read_csv(f) for f in glob.glob("strength-*.csv")], ignore_index=True)
sets["date"] = pd.to_datetime(sets["date"])

# estimated 1RM progression for one lift
bench = sets[sets.exercise.str.lower() == "bench press"].copy()
bench["e1rm"] = bench.weight * (1 + bench.reps / 30)
print(bench.groupby("date").e1rm.max())

# weekly tonnage
sets["volume"] = sets.weight * sets.reps
print(sets.set_index("date").volume.resample("W-MON").sum())
```

## Syncing notes

- Point your sync tool at this folder. There is no database and no lock file, so there is
  nothing to corrupt.
- If two devices edit the same month while offline, your sync tool will leave a conflict
  copy (e.g. `strength-2026-11.sync-conflict-....csv`) next to the original. The app
  ignores files it does not recognise, so nothing breaks — merge the two by hand when
  convenient.
- Editing a CSV on your laptop is fine. The app re-reads the folder on resume and with the
  refresh action, so external edits show up.

<!-- uncomplicated-docs v6 — this file is generated by the app; edit a copy, not this. -->
