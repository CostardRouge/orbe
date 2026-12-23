<p align="center">
  <img src="../docs/orbe/banner.fr.jpg" alt="Orbe, un accueil calme pour Google TV : les applis en sphères sur un dégradé menthe, avec l'heure, la date et l'air de la maison sur une ligne." width="900">
</p>

<p align="center">
  <a href="README.md">English</a> · <b>Français</b>
</p>

<p align="center">
  <a href="https://costardrouge.github.io/orbe/fr/"><b>L'essayer dans le navigateur</b></a> ·
  <a href="#ce-que-ça-fait">Ce que ça fait</a> ·
  <a href="#ma-façon-de-faire">Ma façon de faire</a> ·
  <a href="#installer">Installer</a> ·
  <a href="#ladapter">L'adapter</a> ·
  <a href="#crédits">Crédits</a>
</p>

La plupart des télés s'ouvrent sur les priorités de quelqu'un d'autre : des rangées sponsorisées, des bandes-annonces qui
se lancent seules, un menu qui change tous les mois. Orbe s'ouvre sur vos applis, l'heure, et rien d'autre.

C'est ma version de [cleanyourtv](https://github.com/Gathin23/cleanyourtv), le projet qui débarrasse Android TV et
Google TV de leurs pubs. Orbe garde ses fondations et redessine l'accueil. Toutes les captures de cette page viennent de
ma propre télé.

## Ce que ça fait

### Vos applis, en sphères

Des icônes rondes en quinconce, centrées sur ce qu'on voit vraiment de chaque logo. La sphère choisie se soulève, les
autres ne bougent pas. Trois densités, autant de pages qu'il en faut, et une barre de verre pour les applis, les sources
et les réglages.

<img src="../docs/orbe/sidebar.jpg" alt="L'accueil en sphères sur une palette nuit animée, avec la barre de verre ouverte sur Applis, Sources et Réglages" width="900">

### Un centre de contrôle

Une pression sur Paramètres, et des bulles de verre descendent par-dessus ce qui passe à l'écran : réseau, Bluetooth,
AirPlay, Cast, volume, sources, minuterie, clair ou sombre, veille. Une bulle n'affiche que ce qu'elle sait lire sur la
télé, et reste à jour tant qu'elle est ouverte.

<img src="../docs/orbe/control-center.jpg" alt="Le centre de contrôle : des bulles de verre pour le Wi-Fi, le Bluetooth, AirPlay, le volume et la veille, sur l'accueil assombri" width="900">

### Des réglages qu'on voit

À l'ouverture des réglages, l'accueil recule et devient son propre aperçu. Chaque choix s'applique tout de suite, sur le
vrai écran : pas de bouton Appliquer, rien à imaginer.

<img src="../docs/orbe/settings-background.jpg" alt="Les réglages de l'accueil : l'accueil réduit en aperçu à gauche, un panneau de verre avec le style, la palette, la forme et la direction à droite" width="900">

### Des fonds dessinés, pas téléchargés

Sept palettes, trois formes de dégradé et sept animations lentes, toutes dessinées par le lanceur. Le clair et le sombre
suivent le lever et le coucher du soleil, calculés sur la télé sans rien demander à personne.

| | |
|---|---|
| <img src="../docs/orbe/aurora-mint.jpg" alt="Animation Aurore, palette menthe"> | <img src="../docs/orbe/aurora-night.jpg" alt="Animation Aurore, palette nuit"> |
| <img src="../docs/orbe/aurora-lagoon.jpg" alt="Animation Aurore, palette lagon"> | <img src="../docs/orbe/light.jpg" alt="L'apparence claire"> |

### L'air de la maison

À côté de l'heure : la température intérieure, le CO₂, la température dehors. Le CO₂ passe à l'ambre à 1000 ppm, quand il
est temps d'ouvrir une fenêtre. Les chiffres viennent de votre propre Home Assistant, par un module facultatif,
[House Air](../addons/house-air/). Un capteur muet disparaît de l'écran ; un vieux chiffre n'est jamais montré comme neuf.

<img src="../docs/orbe/house-air.jpg" alt="Le module Air maison, avec la température, l'humidité, le CO₂ et les particules fines de chaque pièce, en valeurs de démonstration" width="900">

*Les valeurs de ces captures sont des valeurs de démonstration. L'affichage marche sur ma télé ; la liaison avec de vrais
capteurs est écrite et testée, mais ne tourne pas encore chez moi.*

## Ma façon de faire

- **L'accueil n'a pas accès à Internet.** Le lanceur ne demande pas cette permission à Android : il ne peut donc rien
  envoyer nulle part. Quand il faut du réseau, c'est une appli à part, qui le demande ouvertement et ne fait qu'une chose.
- **Le moins de confiance possible.** House Air n'a pas les clés de Home Assistant. Il lit un seul message, par une
  connexion chiffrée, et un compte qui n'a le droit de lire que ce message lui suffit.
- **Rien d'irréversible.** Pas de root, rien de flashé. Les applis du constructeur sont désactivées, jamais désinstallées,
  et un script remet tout en place.
- **Un fork, pas une réécriture.** Chaque ajout est un réglage éteint par défaut, et un seul thème les allume tous. Les
  progrès du projet d'origine peuvent y être fusionnés : [cette page](../docs/orbe/UPSTREAM.md) (en anglais) dit comment.
- **Jugé depuis le canapé.** Un écran est fini quand il marche à la télécommande, à trois mètres, sur la vraie télé.

Je conçois et je teste ; le code est écrit avec [Claude Code](https://claude.com/claude-code).

## Installer

Il faut une télé Android TV ou Google TV (Android 8 ou plus récent), un ordinateur sur le même réseau, JDK 17 et le SDK
Android (platform 34, build-tools 34.0.0). Il n'y a pas d'APK tout prêt : on construit le sien, en quelques commandes.

> [!IMPORTANT]
> Le script d'installation fait d'Orbe l'accueil par défaut et désactive celui d'origine. Lisez d'abord les
> [règles de sécurité](../PROMPT.md) du projet d'origine et [comment revenir en arrière](../docs/restore.md) (en anglais).
> Orbe n'a été essayé que sur une télé, une Philips TA5 sous Android 14.

Activez le débogage USB ou réseau sur la télé, puis :

```bash
git clone https://github.com/CostardRouge/orbe
cd orbe
python3 -m venv tools/venv && tools/venv/bin/pip install -r tools/requirements.txt
```

Construisez et installez le lanceur, avec l'adresse de votre télé, puis envoyez le thème qui lui donne l'allure d'Orbe :

```bash
TV_HOST=192.168.1.50 HOME_KEY_SERVICE=1 launcher/build-and-install.sh
```

```bash
TV_HOST=192.168.1.50 tools/theme.sh themes/orbe
```

Coupez le débogage une fois fini. Le [README d'origine](../README.md) (en anglais) couvre le reste : enlever les applis
imposées, Windows, les boutons de la télécommande, et plus de trois cents télés testées.

## L'adapter

Presque tout se change sur la télé : maintenez OK sur le bouton des paramètres, ou ouvrez **Réglages** dans la barre de
gauche. Pour garder une allure et la partager, copiez [`themes/orbe/config.json`](../themes/orbe/config.json) et changez
ce que vous voulez :

| Clé | Valeurs |
|---|---|
| `home_layout` | `spheres` ou `grid` |
| `sphere_density` | `airy`, `standard`, `dense` |
| `header_style` | `line` ou `classic` |
| `appearance` | `dark`, `light`, `auto` |
| `background` | une couleur, un dégradé ou une animation, avec sa palette |
| `control_center_size` | `compact`, `medium`, `large` |

Chaque clé est décrite dans [`themes/README.md`](../themes/README.md) (en anglais). Les écrans propres à Orbe sont en
français et en anglais ; le lanceur parle les [autres langues](../docs/launcher.md) du projet d'origine, avec les ajouts
d'Orbe en anglais.

## Où ça en est

Orbe est l'accueil de ma télé. C'est un projet personnel, partagé tel quel : le [journal](../CHANGELOG.md) (en
anglais) dit ce qu'il contient. La suite : de vrais capteurs dans la ligne du haut, d'autres télés, et des captures en
anglais. Les idées et les bugs signalés sont les bienvenus.

## Crédits

Orbe existe grâce à [cleanyourtv](https://github.com/Gathin23/cleanyourtv), de Gathin et de ses contributeurs : le
lanceur de départ, les outils, les règles de sécurité, les listes de télés testées et la plupart des modules sont d'eux.
Si ce projet vous sert, mettez d'abord une étoile [au leur](https://github.com/Gathin23/cleanyourtv).

L'allure doit beaucoup à tvOS et à macOS. Orbe n'est affilié ni à Apple, ni à Google, ni à Philips, ni aux applis
visibles ici ; les noms et les logos appartiennent à leurs propriétaires. La police est
[Outfit](https://fonts.google.com/specimen/Outfit), sous licence SIL Open Font License.

[Licence MIT](../LICENSE), comme le projet d'origine.
