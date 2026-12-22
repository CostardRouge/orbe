# Living next to upstream

Orbe is a fork of [cleanyourtv](https://github.com/Gathin23/cleanyourtv). Most of this repository is upstream's work
and stays as upstream wrote it, so that taking its updates stays easy.

## What belongs to Orbe

| Path | What it is |
|---|---|
| `.github/README.md`, `.github/README.fr.md` | The front page. GitHub shows this one before the root `README.md`, which stays upstream's. |
| `CHANGELOG.md` | What Orbe adds, version by version. |
| `docs/orbe/` | This page, the screenshots and `social-preview.jpg`, the picture for GitHub's Settings > Social preview. |
| `themes/orbe/` | The theme that turns Orbe's look on. |
| `addons/house-air/` | The House Air add-on. |
| `launcher/` | Upstream's launcher, plus `SphereGrid`, `HomeSheet`, `Backdrop`, `Appearance`, `CcIcon` and `HouseAir`, and a rewritten `QuickSettingsActivity`. |

The launcher keeps its package name, `com.gathin.tvhome`, so upstream's scripts work unchanged. It also means that Orbe
and upstream's launcher replace each other on a TV: only one of them can be installed.

## Taking upstream's updates

Once per clone:

```bash
git remote add upstream https://github.com/Gathin23/cleanyourtv
```

Then, each time, on a branch of its own:

```bash
git fetch upstream
git switch -c sync-upstream main
git merge upstream/main
```

Conflicts are most likely in `MainActivity.java`, `Config.java`, `config.xml` and the `strings.xml` files. Before
merging the branch into `main`, run the checks below and look at Home on a real TV.

## Checks

```bash
tools/venv/bin/python -m unittest discover -s tests
(cd launcher && ./gradlew testReleaseUnitTest lintRelease assembleRelease)
(cd addons/house-air && ./gradlew testReleaseUnitTest lintRelease assembleRelease)
```

## Settings for one TV

What only makes sense in one house (dock apps, hidden apps, the Live TV app) stays out of `main`. Keep it in a theme
folder of your own outside the checkout, or in a branch whose last commit holds it.
