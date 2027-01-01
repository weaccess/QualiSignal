# QualiSignal

Application Android de mesure de la qualité vocale sur Rainbow et de la mobilité LTE. Depuis la V2.8.0, l’icône porte le nom **QualiSignal**. Le paquet Android reste `fr.weaccess.terrain`. Installer la version signée par-dessus la précédente pour conserver les sessions et le coffre local.

## V2.12.0 · Diagnostic radio et zones à contrôler

La première page des nouveaux PDF affiche la couverture, le RSRP moyen et le profil des points dans l’ordre du parcours. Les indicateurs réseau reprennent les débits TCP moyens par sens et les résultats de ping disponibles. La couverture est calculée sur les relevés LTE valides de toute la session. Le graphique utilise les valeurs des repères, comme la carte. Sans repère exploitable, la synthèse présente la répartition des relevés disponibles.

Une **zone à contrôler** regroupe les points consécutifs dont le RSRP est strictement inférieur au seuil jaune configuré (−105 dBm par défaut). Un point isolé suffit. Un point sans mesure ou dont le RSRP atteint le seuil interrompt la zone. Le classement commence par le RSRP le plus faible. Les mesures de la voisine et du réseau sont celles du point le plus faible de chaque zone.

- Une ou deux zones sont présentées sous forme de fiches. À partir de trois zones, un tableau reprend les cinq plus faibles au maximum.
- Le comparatif des points fixes identifie toutes les zones, y compris celles qui se poursuivent sur la page suivante. Le surlignage des voisines commence à +5 dB, indépendamment du seuil de couverture.
- En marche, au-delà de cinq zones, le bilan de mobilité affiche un index compact des zones. Les repères et les valeurs RSRP restent disponibles dans `marche.csv`.
- Les rubriques voix apparaissent uniquement quand la session comporte un essai voix. Le PDF contenu dans le ZIP suit les mêmes règles et le format des CSV reste inchangé.

## V2.11.0 · Comparaison des cellules voisines

Dans **Radio**, la colonne **Écart** indique le RSRP de chaque voisine moins celui de la cellule de service. Dans l’application et le PDF, le surlignage jaune commence à **+5 dB inclus**. Pour une servante à −103 dBm, une voisine à −98 dBm est surlignée (+5 dB). À −99 dBm, l’écart de +4 dB reste visible sans surlignage. Les pastilles conservent les couleurs des seuils radio.

La comparaison en direct et au toucher exige deux mesures valides de cinq secondes au plus, espacées de deux secondes au maximum. Un tiret indique que la comparaison est indisponible. Le surlignage concerne uniquement la puissance reçue. Les critères des alertes de mobilité en marche restent inchangés.

La synthèse du PDF indique le plus grand écart instantané positif observé pendant la session, avec l’heure relative et les deux cellules, même sans plan. Les fiches comparent les **RSRP médians** de chaque point ou les valeurs au toucher pour un repère radio. Un pic bref peut donc apparaître uniquement dans la synthèse. Le PDF contenu dans le ZIP reprend ces indications.

## V2.10.0 · Niveaux de signal et cartes de chaleur

### Niveaux de signal et plans

Dans **Réglages → Niveaux de signal**, saisir les trois valeurs minimales incluses pour chaque indicateur. Chaque seuil doit être strictement inférieur à celui qui le précède. Le bouton **Rétablir les valeurs par défaut** remplit le formulaire. **Enregistrer** applique les modifications et les mémorise sur le téléphone.

| Indicateur | Vert | Jaune | Orange | Rouge |
|---|---|---|---|---|
| RSRP (dBm) | ≥ −95 | −105 à < −95 | −115 à < −105 | < −115 |
| RSRQ (dB) | ≥ −10 | −15 à < −10 | −20 à < −15 | < −20 |
| RSSNR (dB) | ≥ 13 | 0 à < 13 | −5 à < 0 | < −5 |

Le gris identifie les valeurs indisponibles ou trop anciennes. Un RSSNR de 0 dB reste une mesure valide. Les seuils de couleur ne changent ni les données brutes ni les alertes de mobilité. La couverture RSRP indique la part des relevés valides en vert ou jaune. Un changement de seuil recalcule ce pourcentage pour tout le parcours en cours. Les parcours clôturés conservent leurs seuils, y compris si un retour MOS complète le rapport.

Les cartes du PDF adaptent le diamètre des repères à la surface du plan, au nombre de points et à la distance entre voisins. Un trait fin relie un numéro décalé à sa position réelle. Les flèches du parcours relient les positions mesurées. Pour plus de dix points, la page de carte passe en A4 paysage si cela agrandit le plan. Les tableaux et les fiches restent en portrait.

### Carte de chaleur

Dans **Plan → Points fixes**, choisir l’indicateur puis activer **Carte de chaleur** sous le plan. L’affichage par points reste le choix initial. Le téléphone mémorise le réglage. Sur un plan dense, zoomer pour retrouver les numéros des repères.

La teinte représente une estimation locale du RSRP, du RSRQ, du RSSNR ou des notes vocales disponibles. Les mesures proches ont plus de poids. La couleur suit les seuils du parcours et s’estompe jusqu’à devenir transparente au-delà d’un rayon limité à 14 % du grand côté du plan et à 26 % du petit côté. Le calcul ignore les murs et les obstacles. Les zones sans teinte restent sans estimation.

Chaque repère conserve la couleur de sa propre mesure. Les valeurs absentes apparaissent en gris et sont exclues du calcul. Plusieurs essais au même endroit contribuent à la moyenne locale et restent distincts dans les fiches. Les statistiques et les fichiers CSV utilisent uniquement les mesures enregistrées.

Dans **Rapports → Exporter PDF** ou **Exporter ZIP**, choisir la session puis vérifier le réglage **Carte de chaleur** au-dessus de la liste des cartes. Il reprend le choix du plan et peut être modifié pour cet export. Le rapport contient une page par carte sélectionnée. Le tracé seul et le bilan de mobilité ne changent pas. Les deux rendus sont conservés dans le stockage privé de l’application pour les nouveaux rapports. Les anciennes sessions sans ce second rendu restent exportables avec leurs cartes d’origine.

## V2.9.0 · Rapports et mesures

- **Export PDF et ZIP** propose les cartes disponibles pour la session. Les fiches regroupent les résultats radio, voix et réseau par point. Le PDF et ses tableaux sont préparés ensemble. En cas d’échec de la mise à jour, la version complète précédente reste exportable. Les rapports des versions antérieures restent disponibles.
- **Plan** conserve les retours MOS en attente jusqu’au changement effectif d’image. Choisir **Attendre** pour les recevoir ou **Changer de plan** pour y renoncer une fois la nouvelle image chargée. Une annulation ou une image illisible laisse l’ancien parcours en place.
- **Import du ZIP de la station** complète les notes par point ou par appel en marche et indique le nombre d’essais effectivement améliorés. Les notes retenues figurent dans `visqol.csv` et dans l’historique local après réouverture. Le chargement de l’historique se fait en arrière-plan.
- **Réseau** utilise le total des datagrammes UDP émis dans chaque sens, y compris pour détecter les pertes en fin d’essai. Un compteur manquant ou incompatible produit une mesure partielle avec des pertes indisponibles.
- **Android** utilise le gestionnaire de retour AndroidX et exclut les données privées de la sauvegarde et du transfert entre appareils. La compilation désactive le gestionnaire de confiance de débogage de Smack 4.4.8 qui acceptait tout certificat. Les connexions ordinaires gardent la validation TLS de la plateforme.

### Lecture rapide

- **Mesure** est l’accueil par défaut. Dans **Réglages → Écran d’accueil**, choisir l’un des cinq onglets. Ce choix est mémorisé pour le prochain démarrage et le bouton Retour. La jauge affiche le MOS réseau estimé par Rainbow, avec le RTT moyen, la dernière gigue et les pertes disponibles. Les niveaux de la cellule sont les relevés courants du téléphone. Un tiret indique une valeur indisponible. Les repères de qualité (4 et 3,5) sont indicatifs.
- **Connexion Rainbow** ouvre la connexion. Les réglages du bandeau et **Compte Rainbow** permettent de choisir le serveur et d’accéder au MFA. Après connexion, **Lancer le test d’écho** prépare l’essai sur un mobile. Les tests à deux téléphones, le poste PBX et les statistiques détaillées sont accessibles par **Tests avancés**.
- **Plan** permet de choisir une image et de basculer entre points fixes et marche. Pour les appels, démarrer une mesure, choisir **Appels sur plan**, puis le trajet. Toucher une position pour la sélectionner et confirmer avec **Lancer le test**. Sans appel ni test réseau armé, utiliser **Enregistrer le repère**. En marche, chaque toucher continue à poser directement un repère de passage.
- **Voir le résultat** ouvre la fiche d’un essai voix. **Diagnostic radio** affiche les relevés horodatés du point et les cellules voisines. Un trait vertical bleu marque un changement de cellule observé. Les périodes sans mesure récente ne sont pas interpolées. **Retester ce point** crée une nouvelle mesure à la même position. Les essais précédents restent disponibles dans **Tous les points**.
- Dans **Radio**, le tableau sous **Cellule de service** indique le PCI, l’EARFCN, le RSRP (dBm) et le RSRQ (dB) de chaque voisine LTE publiée par le modem. **Réseau** et **Rapports** donnent accès aux tests de données et aux exports. Le drapeau sert à signaler un incident pendant le parcours. Le bouton **Arrêter** du bandeau clôt le parcours et prépare le rapport.
- **Rapports → Supprimer tous les rapports → Tout supprimer** efface définitivement les sessions locales, leurs PDF, les mesures CSV, les notes ViSQOL et les enregistrements audio associés. Terminer la mesure et attendre les retours MOS, les calculs et les exports avant de confirmer. Les fichiers déjà exportés, les paramètres et les accès Rainbow sont conservés.

## V2.7.0 · Écho Rainbow expérimental

1. Sur un Android 10 ou ultérieur, démarrer une mesure et se connecter dans **Mesure** avec un compte dédié à l’environnement sélectionné. Commencer par la Sandbox. Vérifier séparément la production avec un compte autorisé. L’accès à l’écho dépend des droits ALE et de la disponibilité du service.
2. Choisir **Lancer le test d’écho**, autoriser l’essai et garder l’écran actif. Le délai maximum de 20 s inclut l’établissement. L’arrêt est demandé avec 2 s de marge, après environ 9 s de média ou au neuvième relevé SDK si celui-ci arrive plus tôt. Un échec ou une annulation arrête la série. Quitter le premier plan désarme les essais.
3. Dans **Plan → Points fixes → Appels sur plan**, choisir **Écho ALE**. Toucher une position après l’armement puis appuyer sur **Lancer le test**. En **Marche → Appels marche**, choisir le nombre de répétitions et le repos. Les appuis marquent le parcours. La note d’un appel en déplacement couvre toute sa durée.
4. Arrêter la mesure et exporter le ZIP. Vérifier les horodatages du CSV principal, les événements LTE et les interruptions WebRTC. Les colonnes finales de gigue et de pertes correspondent au dernier intervalle disponible. Les changements de cellule observés nécessitent confirmation par les traces réseau.

**Interprétation** — ALE est la moyenne réseau fournie par le SDK sur des relevés valides. Une catégorie qualitative ne produit jamais une note. Le mode écho vérifie un pilote de quatre tons puis la phrase montante synthétique envoyée à 2 s. Les callbacks WebRTC traitent les échantillons en mémoire. L’écho ne crée aucun WAV. ViSQOL A/R requiert une phrase complète, une corrélation temporelle et une enveloppe compatibles. Une case vide accompagnée du diagnostic dans visqol.csv indique un retour inexploitable. Aucun sens individuel ne peut être déduit de cette boucle. Pour les deux notes indépendantes, choisir la station appairée.

**Validation sur appareil nécessaire** — Le SDK 2.83.0 coupe la piste distante à la connexion. L’application demande son rétablissement uniquement en présence d’un unique appel d’écho identifié et sans appel PBX. La compilation neutralise la demande vidéo automatique du gestionnaire d’écho dans l’APK et exclut la permission caméra. Vérifier sur le terminal la présence des callbacks, le son retourné, les permissions et la libération. Le résultat expérimental ne constitue pas un étalonnage commercial.

Le mode manuel entre contacts est retiré. Le poste de test PBX en production doit répondre automatiquement côté autocommutateur. Le trajet d’écho ALE ne traverse pas nécessairement cette passerelle.

## Compiler et publier avec GitHub Actions

Le workflow [QualiSignal Android](https://github.com/weaccess/QualiSignal/actions/workflows/android.yml) réalise les tests et la compilation sur les propositions de modification vers `main` et les envois sur `main`. Les rapports de tests sont conservés sept jours.

Pour contrôler la signature sans publier, sélectionner **Actions → QualiSignal Android → Run workflow → main**. Une machine distincte signe l’APK sans récupérer ni exécuter le code du dépôt. Le contrôle vérifie le certificat de la V2.6.0 et l’alignement de l’APK. L’artefact signed-… conserve l’APK et son empreinte pendant un jour. Cet essai ne crée ni tag ni release.

Pour publier une version, attendre le succès des contrôles sur `main` et pousser un nouveau tag stable au format `vX.Y.Z`. Exemple pour la V2.12.0 depuis une copie à jour du dépôt avec un répertoire de travail propre.

```bash
git switch main
git pull --ff-only
git tag -a v2.12.0 -m "QualiSignal 2.12.0"
git push origin refs/tags/v2.12.0
```

Le commit doit appartenir à `main`. Le workflow vérifie le numéro, exécute les tests, compile, signe, vérifie le certificat puis crée une nouvelle release avec l’APK, son fichier SHA-256 et les notes de version. Une release existante est conservée. Le tag doit être créé par un utilisateur autorisé, sans utiliser le jeton automatique d’un autre workflow.

Le tag détermine le numéro affiché et le code Android. Chaque composant accepte de 0 à 999 sans zéro initial. Le code est calculé par `X × 1 000 000 + Y × 1 000 + Z` pour les versions postérieures à 2.6.0. La version historique 2.6.0 conserve le code 9. Pour reproduire la compilation localement, exécuter `gradle -PqualisignalVersion=2.12.0 testDebugUnitTest lintDebug lintRelease assembleRelease` en remplaçant le numéro par celui du tag souhaité.

La signature nécessite les deux secrets d’environnement `ANDROID_KEYSTORE_B64` et `ANDROID_KEYSTORE_PASSWORD` dans `android-signing`. Réserver cet environnement à la branche `main` et aux tags `v*.*.*`. Les modifications du workflow et les droits de création de tags doivent rester sous le contrôle des mainteneurs de confiance. Ne jamais déposer de clé privée, de mot de passe ou d’identifiants Rainbow dans Git. Conserver une sauvegarde indépendante du fichier de signature et de son mot de passe.


## Marche et mobilité LTE

Cette version de test Android 10 ou ultérieur suit les changements de cellule pendant un parcours. Elle fonctionne sans root. Le mode **Points fixes** conserve les cartes MOS et les tests de débit de la V2.5. Le mode **Marche** enregistre des repères manuels et associe les changements de cellule à la voix au fil du trajet. Un appel peut traverser plusieurs cellules.

## Premier essai sur site

1. Installer l’APK sur le mobile de terrain en mise à jour de la V2.5. Exporter le dernier parcours au préalable. Pour le retour automatique du MOS montant, utiliser une station en V2.4 ou ultérieure, idéalement la même version. Conserver deux comptes Rainbow de test distincts sur le même serveur, en contact l’un avec l’autre.
2. Sur le mobile, autoriser la localisation précise et activer la localisation du système. Choisir la SIM de données LTE privée. Pour le test radio, désactiver le Wi-Fi et vérifier l’accès affiché. Un VPN peut aussi changer le chemin des paquets. L’accès indiqué est le réseau par défaut vu par Android. Synchroniser les horloges des mobiles et du réseau.
3. Pour la voix, connecter les deux comptes dans **Mesure**. Sur la station, toucher **Démarrer → Mesure → Station fixe**, saisir l’e-mail du compte terrain, choisir un code commun à six chiffres, autoriser suffisamment d’appels pour le parcours et armer. Garder les deux applications visibles, écrans allumés. Laisser activé le retour MOS sur les deux appareils pour recevoir les notes par message Rainbow.
4. Sur le mobile, ouvrir **Plan → Marche**, importer le plan sous forme d’image puis toucher **Démarrer**. Le suivi LTE peut aussi fonctionner seul, sans plan et sans appel. Marquer le départ sur le plan avant de bouger.
5. Pour ajouter la voix, toucher **Appels marche**, renseigner l’e-mail de la station et le code commun, accepter la capture et lancer. Les valeurs proposées sont trois appels directs Rainbow de 60 s au maximum, sonnerie comprise, avec un repos de cinq secondes minimum. Le calcul local peut prolonger la pause. La série reste limitée à deux heures et cent appels. La radio reste suivie pendant les pauses.
6. Toucher sa position réelle toutes les 5 à 10 s si possible, aux changements de direction, aux portes et au point d’arrivée. Un appui place un repère même en communication. Le zoom à deux doigts facilite le placement. Pour la recette, refaire le trajet en sens inverse et comparer les transitions sur les deux passages. Respecter les consignes de déplacement du site.
7. Consulter **Chronologie**, **Matrice**, **Voisines fortes** et **Notes par appel**. **Arrêter la série** coupe la voix et permet de continuer le parcours radio. **Arrêter** termine la mesure et génère le PDF. Attendre la fin des calculs et des retours avant d’exporter dans **Journal**. En cas de retour manquant, importer le ZIP de la station. Exporter avant de changer de mode, de plan ou de session. Le ZIP contient de l’audio et des informations réseau sensibles.

## Interpréter le rapport

Sans essai voix, le PDF et sa copie dans le ZIP présentent uniquement les mesures radio et réseau. Le comparatif des points indique alors l’EARFCN et le nombre de voisines. Les pages de marche et le journal suivent la même règle. Se connecter à Rainbow ou armer une série ne suffit pas à afficher les rubriques voix. Un essai lancé reste visible même sans décroché ou sans score. Les fichiers CSV conservent leurs colonnes.

- Les ronds numérotés indiquent les appuis. Les carrés T1, T2… correspondent aux transitions, en bleu par défaut, orange pour un retour rapide et rouge pour une interruption WebRTC proche. Le rouge est prioritaire. Les détails restent dans la chronologie même si deux carrés se superposent.
- La position est interpolée dans le temps sur le segment entre deux repères espacés de 60 s au plus. Une transition sans encadrement reste dans les tableaux. L’estimation suppose une vitesse constante sur chaque segment.
- Le premier relevé daté de la nouvelle cellule donne l’heure de détection. La comparaison utilise l’ECI quand il est présent des deux côtés, sinon la paire EARFCN et PCI. Une rupture de suivi, une mesure trop ancienne, un changement de SIM de données ou de PLMN réinitialise la comparaison. Les relevés âgés de plus de cinq secondes sont écartés. Le modem détermine la cadence et les voisines disponibles.
- La matrice distingue A → B et B → A. La colonne en appel exige que les deux relevés appartiennent à la même communication active. Une resélection hors appel est possible. Confirmer les handovers, les échecs et les durées réelles avec les traces RRC du réseau. Le temps entre deux relevés mesure la précision du suivi.
- Les seuils de diagnostic initiaux sont fixes. Un retour A → B → A en dix secondes au plus est compté sur le retour. Une alerte signale la même meilleure voisine visible à au moins 6 dB au-dessus de la servante sur trois relevés distincts au minimum couvrant cinq secondes ou plus. Examiner le voisinage, les priorités et les fréquences avant de conclure.
- Les écarts de compteurs WebRTC reçus sur le mobile sont rapprochés d’une transition du même appel à ±2 s. Les fenêtres peuvent partager une interruption. Le cumul de session la compte une seule fois. La proximité temporelle ne démontre aucun lien causal. Une valeur absente reste vide dans les CSV et apparaît sous forme de tiret dans le rapport.
- Le MOS ViSQOL de chaque sens résume les phrases exploitables de l’appel appairé. Pour obtenir un MOS par emplacement, effectuer aussi une campagne en **Points fixes**. Le débit par point et le débit manuel sont suspendus en marche. Le ping continu configuré reste disponible.

## Fichiers supplémentaires dans le ZIP

| Fichier | Contenu |
| --- | --- |
| marche.csv | Coordonnées des repères, heures, ID d’appel et cellule au passage |
| transitions.csv | Heure UTC, temps relatif, cellules et niveaux avant et après, position estimée, accès, pertes, gigue, masquage et coupures |
| matrice.csv | Nombre de transitions par paire orientée, présence en appel, retours et interruptions proches |
| interruptions.csv | Variations positives des compteurs d’interruptions par appel |
| voisines_fortes.csv | Couple servante et voisine, écart et durée observée au déclenchement |
| appels_marche.csv | État, durée, transitions et MOS ViSQOL par appel appairé |

La classe Walk contient la détection et les seuils, WalkUi les commandes et WalkReport la cartographie et les pages PDF. Les tests de mobilité et le plan de démonstration utilisent des données fictives. Avant toute recette, confronter un parcours témoin à des traces réseau et à une écoute réelle sur les deux terminaux.

## Fonctions réseau et voix en points fixes


Cette version ajoute les tests réseau sur le mobile. Android 10 ou plus récent, sans root. La V2.4 de la station conserve le même protocole de retour MOS. Les additions réseau se trouvent dans Bench, BenchLog et PerfClient. Le client Java implémente le protocole iPerf3 en flux unique. Le serveur est à fournir sur une machine du réseau de test.

## Préparer le serveur iPerf3

Utiliser un serveur dédié accessible en IPv4 depuis le réseau à qualifier. Pour une mesure du chemin LTE privé, privilégier un serveur câblé du côté du réseau de données de l’EPC. Restreindre l’accès au réseau des terminaux de test. L’adresse de la station Rainbow n’est pas automatiquement celle du serveur de débit. Sur Debian ou Ubuntu avec iPerf3 installé, démarrer le service s’il ne tourne pas déjà.

```bash
iperf3 -s -p 5201
```

Autoriser le port choisi en TCP et UDP. Prévoir un seul test simultané par instance de serveur. Le client ne prend en charge ni iPerf2 ni l’authentification iPerf3. Utiliser uniquement des destinations autorisées. Le protocole est testé localement avec les serveurs iPerf3 3.18 et 3.19.1. La documentation du serveur se trouve sur https://software.es.net/iperf/invoking.html.

## Première mesure

1. Sur le mobile, désactiver le Wi-Fi si le test doit emprunter la SIM LTE privée. La V2.5 utilise le routage par défaut du système. Vérifier l’accès indiqué et la cellule. La présence d’une cellule LTE n’exclut pas un acheminement par Wi-Fi ou VPN.
2. Avant de démarrer la session, ouvrir **Réseau → Configurer**. Renseigner l’adresse IPv4 ou le nom DNS du serveur, son port, puis sélectionner TCP et UDP. Commencer par 5 s par sens et 1 000 kbit/s en UDP. Les tests de capacité TCP utilisent le débit disponible et peuvent consommer beaucoup de données.
3. Facultatif, saisir jusqu’à trois cibles ICMP séparées par une virgule. Pour un ping seul, décocher TCP et UDP. Le ping est indépendant du service iPerf3. La cible doit répondre aux requêtes ICMP. L’application interroge chaque destination environ une fois par seconde en session au premier plan. Si une requête est en cours, la suivante attend. Les valeurs sont mémorisées dans les paramètres. Réactiver les tests à chaque redémarrage de l’application.
4. Pour une mesure sans plan ni Rainbow, valider avec **Activer**, puis choisir **Lancer ici**. Le bouton **Annuler** interrompt le test en cours. **Arrêter** termine la session, y compris les pings.
5. Pour une recette sur plan, cocher **Tester chaque point du plan** au moment de configurer le réseau. Dans **Plan**, importer le plan et démarrer. Sélectionner un emplacement puis lancer le test réseau. Pour combiner voix et données, armer au préalable la station puis **Appels sur plan** sur le mobile. Quand le mode voix est désarmé, les tests de données restent actifs.
6. Rester au même point jusqu’à la fin des tests. La limite de 60 s s’applique à l’appel, sonnerie comprise. Le débit suit le raccrochage et la fin du calcul local. Le ping peut se poursuivre pendant l’appel. Par défaut, les quatre mesures de débit occupent 20 s plus les transitions et connexions. Garder l’écran actif. Le passage en arrière-plan interrompt les tests du point.
7. Attendre la confirmation du MOS montant, puis **Arrêter → Rapports → Exporter ZIP**. Le rapport PDF est également disponible séparément. Utiliser **Désactiver** dans Réseau après l’arrêt pour revenir aux seuls relevés radio et voix.

## Résultats réseau

- **PDF** commence par une synthèse de la session et des pings par cible. Chaque fiche regroupe les mesures voix, radio et réseau du même essai, avec les débits par sens, la gigue, les pertes UDP, les pings et les éventuelles erreurs. Les tests réseau seuls disposent de leur propre fiche.
- **reseau.csv** contient une ligne par test et par cible, le repère, les coordonnées du plan, l’identifiant commun à l’appel, le contexte radio, l’heure UTC, le débit de réception en Mbit/s, la gigue en ms et les pertes en pourcentage. Le PCI dans la fiche réseau est observé au début du point. Chaque ligne de débit conserve aussi les données radio disponibles au début de la phase. Une mesure libre porte la mention Libre.
- **ping.csv** conserve les mesures ICMP et leur phase pour distinguer repos, voix et charge. Une cible injoignable avec expiration est comptée en perte. Un refus d’accès à la commande ping, un échec DNS ou une réponse illisible sont classés indisponibles. L’absence de mesures valides ne vaut jamais 0 ms. Le P95 correspond au rang supérieur des temps de réponse reçus.
- **CSV de session** complète la chronologie de la V2.4 avec RSSI, CQI et Timing Advance bruts, lorsque le téléphone les publie. Le RSSI est exprimé en dBm. Le Timing Advance reste un indice radio. Ne pas l’interpréter comme une distance précise en intérieur.
- Le test de débit utilise un flux dans chaque phase sélectionnée, dans l’ordre TCP descendant, TCP montant, UDP descendant, UDP montant. La charge UDP est configurable entre 64 et 20 000 kbit/s avec des datagrammes de 1 200 octets. La gigue UDP repose sur les variations du temps de transit des paquets reçus. La perte est estimée à partir des numéros de séquence observés au récepteur. Les datagrammes perdus en fin de fenêtre peuvent être sous-estimés. Cette gigue est distincte de la gigue RTP de Rainbow.
- Les tests automatisés utilisent des données synthétiques, notamment pour le ping et les cartes. L’interopérabilité iPerf3 a été vérifiée sur boucle locale Linux. Avant la recette, réaliser un essai témoin avec le téléphone, les comptes Rainbow et les serveurs retenus. Les performances peuvent dépendre du téléphone, du routage, du serveur et de la charge des autres utilisateurs.

## Fonctions voix reprises de la V2.4


Utiliser deux comptes distincts sur le même serveur avec les appels et la messagerie directe autorisés.

## Vérification en un appel

1. Sur la station, ouvrir **Mesure → Connexion**, se connecter puis lancer **Démarrer → Station fixe**. Indiquer l’e-mail du compte mobile, un code temporaire commun de six chiffres et une limite de 60 s. Laisser **Retour automatique du MOS ↑ via Rainbow** activé et autoriser la capture. Armer la station et la laisser visible.
2. Sur le mobile connecté à l’autre compte, ouvrir **Plan**, importer le JPG ou le PNG puis toucher **Démarrer → Appels sur plan**. Indiquer le compte de la station et le même code. Activer le retour automatique sur ce téléphone aussi. Armer puis toucher un point du plan. Garder les applications au premier plan.
3. Après raccrochage, attendre le calcul local de chaque côté. Le mobile doit afficher **Rainbow · MOS ↑** et la station **Réception du MOS ↑ confirmée**. Le détail du point indique le nombre de phrases et l’origine de la note. Une confirmation atteste la réception du message même lorsque la station n’a pu noter aucune phrase.
4. Essayer les boutons **MOS ↓**, **MOS ↑**, **Min** et **RSRP**. Les trois cartes MOS figurent aussi au début du PDF d’un parcours qui comprend au moins un appel sur plan. Vérifier les résultats avant export.
5. Pour une campagne, prévoir suffisamment d’appels côté station. En mode Terrain automatique sans plan, les notes montantes reçues sont enregistrées dans l’historique et dans visqol.csv. Les appels simples et les appels PBX restent hors de ce mécanisme.

## Messagerie et gestion des retours

À la fin de chaque appel appairé, la station envoie par la conversation privée du SDK Rainbow un message WT24 qui contient l’identifiant d’essai, trois notes ou marqueurs d’absence et un code d’intégrité. Le mobile acquitte le retour après enregistrement. Ces messages et les éventuelles répétitions restent visibles dans la conversation des deux comptes, selon la politique du serveur. Le plan, les coordonnées, le son enregistré, le code d’appairage en clair et les identifiants de connexion ne sont pas joints à ces messages. Le code à six chiffres sert à relier les deux postes et ne remplace pas l’authentification Rainbow.

Le mobile vérifie l’identité du contact autorisé, la conversation directe, l’essai en cours ou récent et le code d’intégrité. Un doublon ne crée pas de deuxième mesure. La station tente jusqu’à trois envois, avec des intervalles de 15 puis 30 secondes si elle est en ligne et que la confirmation manque. La fenêtre de retour est de trois minutes après l’appel, dans la session chargée. Les transmissions cessent à la fermeture de l’application, au changement de session ou à la déconnexion volontaire. Le mobile accepte un résultat tardif après l’arrêt du parcours et régénère alors le PDF interne et les tableaux. Exporter à nouveau tout fichier copié avant cette mise à jour.

Pour comparer les deux sens, le mobile calcule la médiane des phrases exploitables dans chaque direction. **Min** retient la plus faible de ces deux médianes. Un point sans mesure dans l’un des sens reste gris sur Min. Une note absente ne vaut jamais zéro. Un point partiel peut avoir une note même si une seule phrase est exploitable. Consulter le détail du point avant de conclure.

En cas d’absence du retour, contrôler les deux comptes, le réseau, la compatibilité avec la messagerie privée, le nombre de phrases mesurées et le maintien de la session sur les deux appareils. Le ZIP de la station permet de compléter les données sans attendre une nouvelle tentative. Pour travailler exclusivement par ZIP, désactiver le retour sur les deux appareils avant d’armer.


## Lancer un test à chaque emplacement

1. Sur la station, ouvrir **Mesure → Connexion**. Démarrer la mesure et armer **Station fixe** avec le compte du mobile et le code à six chiffres. Choisir un nombre d’appels au moins égal au nombre de points prévus et une durée maximale de 60 secondes. Laisser l’application visible et le téléphone alimenté. L’armement expire après deux heures.
2. Sur le mobile, autoriser Téléphone, Micro et Position précise et activer la localisation du système pour les relevés LTE. Choisir la SIM privée pour les données. Vérifier la route indiquée dans Radio et désactiver le Wi-Fi si la recette porte sur le réseau LTE. Se connecter dans Voix au même serveur Rainbow avec l’autre compte. Nommer le parcours dans Radio.
3. Dans **Plan**, importer le JPG ou le PNG du bâtiment et appuyer sur **Démarrer**. Un plan correspond à une session. Avant l’armement, on peut enregistrer un repère radio.
4. Appuyer sur **Appels sur plan**. Indiquer l’e-mail de la station et le même code. Régler la limite de durée entre 30 et 60 secondes et le nombre maximal de points, autoriser la capture puis appuyer sur **Armer**. Le téléphone attend le premier toucher. Il n’y a aucun lancement automatique entre deux points.
5. Se placer physiquement à l’endroit à qualifier. Pincer pour agrandir et faire glisser le plan agrandi pour le déplacer. Toucher le plan puis appuyer sur **Lancer le test** pour attribuer un numéro au point. Rester immobile jusqu’au raccrochage. Le plafond demandé de 60 secondes inclut la sonnerie. La libération est demandée 2 secondes avant le plafond. Sans réponse, la tentative s’arrête vers 16 secondes.
6. Attendre la fin du calcul local et des 5 secondes de repos entre essais. Les touchers supplémentaires pendant l’appel et le calcul ne lancent aucun test. Le résultat apparaît dans la fiche du point. Basculer entre MOS et RSRP et consulter **Tous les points**. Deux mesures au même emplacement portent des numéros différents et peuvent se superposer. Elles restent séparées dans le tableau et les exports.
7. Terminer avec **Arrêter** après le dernier appel. Si un calcul est encore en cours, la clôture du parcours attend son résultat. Un passage en arrière-plan désarme les appels. Rester sur la même session pour réarmer. Pour changer de bâtiment ou d’étage, terminer et exporter le parcours précédent.

## Import de secours du sens montant

Le MOS descendant est disponible directement sur le mobile. Chaque station mesure la réception dans l’autre sens. Après arrêt sur les deux appareils, exporter **Rapports → Exporter ZIP** sur la station. Transférer ce ZIP de façon sécurisée vers le mobile. Dans **Rapports → Importer le ZIP de la station**, choisir l’archive avant de démarrer une autre session, de remplacer le plan ou de quitter l’application. L’association concerne le dernier parcours encore chargé. Le mobile lit les notes montantes du fichier visqol.csv dont l’identifiant d’appel correspond exactement à un point. Il ne recopie pas les WAV de la station. Attendre la régénération du PDF puis exporter depuis le mobile. Le secours ne remplace une mesure existante que si le ZIP fournit davantage de phrases exploitables.

## Rapport et exports depuis le mobile

- **Exporter PDF** ou **Exporter ZIP** ouvre la liste des sessions. Choisir la session, cocher les cartes à joindre au PDF et toucher **Continuer**. Décocher toutes les cartes pour ne garder que les bilans, les fiches et le journal. Ce choix s’applique uniquement à cet export. Les anciens rapports sans index de cartes sont exportés en entier.
- **Cartes** propose uniquement les mesures disponibles sur le plan. Les flèches relient les points dans l’ordre des essais. Le trajet entre deux points est indicatif. Une seule page est produite par carte. Jusqu’à dix points, le comparatif figure sous le plan. Au-delà, le rapport regroupe jusqu’à 50 points par page de comparatif. En marche, la carte des transitions inclut le bilan de mobilité. Les repères gris indiquent une donnée absente. Chaque carte radio affiche les seuils du parcours. Pour les MOS, le vert commence à 4 et l’orange à 3,5. La carte du minimum exige une note dans chaque sens au même point.
- **Mesures par point** réunit quatre fiches par page. Le bandeau présente les scores voix. Les cellules LTE et les essais réseau sont affichés côte à côte. Deux essais au même emplacement conservent leurs numéros respectifs. Les coordonnées restent dans les CSV.
- **Exporter ZIP** ajoute au PDF les fichiers points.csv et cellules.csv pour les sessions comportant des points fixes, y compris les repères radio manuels sans appel. Pour ces repères, les champs voix restent vides. Le premier réunit positions en pourcentage, identifiants, temps, états, notes par phrase et par sens, MOS minimum, origine du retour montant, MOS ALE, accès, cellule principale, niveaux, succession des PCI et nombre de voisines. Le second fournit une ligne par point et cellule observée avec les niveaux disponibles. Le ZIP contient également les enregistrements locaux. Le traiter comme un document sensible.
- **Exporter CSV** seul conserve la chronologie brute. Les lignes MES d’un essai sur plan reprennent ses coordonnées. Les colonnes X et Y sont mesurées depuis le coin supérieur gauche de l’image, quelle que soit la position du zoom dans l’interface.

## Lecture des niveaux radio

Les observations s’étendent du lancement au raccrochage, sonnerie comprise. Un relevé n’est compté qu’une fois par horodatage et par cellule. Les observations antérieures au point ou vieilles de plus de cinq secondes sont écartées. Si aucune mesure servante exploitable n’est publiée pendant l’appel, la valeur récente au toucher, lorsqu’elle existe, est distinguée dans les fiches et le CSV.

La cellule principale est celle qui totalise le plus de relevés distincts. En cas d’égalité, la première observée est retenue. Les médianes de RSRP, RSRQ et RSSNR sont calculées séparément sur les valeurs disponibles de chaque cellule. Le RSSNR est exprimé en dB, avec conversion des dixièmes de dB pour Android 10. Les voisines LTE sont regroupées par fréquence EARFCN et PCI.

La fiche PDF affiche jusqu’à trois voisines. Les écarts positifs avec la cellule principale passent en premier, du plus grand au plus petit. Si plus de trois voisines atteignent le seuil de +5 dB, la fiche précise combien l’atteignent. Les places restantes sont attribuées par RSRP maximal décroissant. Le CSV les détaille toutes. Leur absence peut venir du modem ou des permissions. Un changement de PCI doit être vérifié avec les traces réseau.

Les repères correspondent aux points effectivement testés. Seule l’option **Carte de chaleur** ajoute une estimation entre les positions proches. Un score absent et un score faible ont des significations différentes. Toujours examiner le nombre de phrases et les échecs. Un appel de test sur plan concerne le trajet Rainbow direct. Depuis la V2.7 le trajet PBX dispose de son propre test de production.


## Calcul ViSQOL sur Android

Chaque appareil calcule le MOS-LQO à partir du son qu’il reçoit, avec le modèle embarqué. Aucun serveur de calcul ni poste Linux n’est nécessaire. Une connexion Rainbow reste nécessaire pour passer l’appel.

## Vérifier le téléphone sans compte Rainbow

Ouvrir **Mesure**, descendre jusqu’à **ViSQOL / MOS-LQO local** puis toucher **Autotest**. L’app compare la référence avec elle-même puis avec la même phrase où une seconde est remplacée par du silence. Les résultats attendus sont proches de 4,51 et 3,24. Une tolérance absolue de 0,04 par résultat est admise pour ce contrôle logiciel. La durée affichée concerne le calcul de ces deux extraits. Cet autotest ne passe aucun appel et ne mesure aucune liaison radio.

## Lire les résultats

- **Terrain** évalue le sens descendant, de la station au mobile.
- **Station fixe** évalue le sens montant, du mobile à la station.
- Après raccrochage, laisser l’application ouverte jusqu’au résultat. Le calcul se fait en tâche de fond sur le téléphone. Si besoin, le départ de l’appel suivant est retardé pour laisser le temps au mobile de terminer le calcul. La durée maximale demandée pour l’appel reste de 60 secondes, sonnerie comprise.
- Le bloc ViSQOL présente la médiane des extraits exploitables et jusqu’à trois notes par appel. Une phrase manquante ou trop courte apparaît avec un tiret. Vérifier le nombre de phrases et le journal des appels avant de conclure. Une médiane élevée peut masquer une coupure importante sur un seul passage.
- **Mesure → Historique** ou **Rapports → Notes par session** permet de revoir les résultats locaux. Les notes montantes reçues par messagerie sont aussi consultables sur le mobile.
- Le ZIP de chaque session contient un fichier supplémentaire `visqol.csv` lorsqu’un calcul a été enregistré. Il donne le sens, le numéro de phrase, son début détecté en secondes dans le WAV, le MOS-LQO et le diagnostic. Le CSV radio et le PDF d’origine conservent le MOS ALE distinct. Les mesures d’une ancienne session 2.0 ne sont pas recalculées automatiquement.
- Le calcul local concerne les sessions appairées directes. Les appels simples et la route PBX conservent leurs indicateurs ALE et réseau, sans score ViSQOL.

## Préparer deux postes

1. Exporter les mesures importantes avant la mise à jour. La signature est identique à celle de la version 2.1. Autoriser Téléphone, Micro et Position précise pour le relevé LTE, ainsi que les appareils à proximité si besoin.
2. Préparer deux comptes de test distincts sur le même serveur, ajoutés aux contacts synchronisés l’un de l’autre. Fermer les autres clients de ces comptes pour éviter une réponse concurrente. Renouveler tout secret déjà communiqué. Ne pas utiliser de comptes personnels.
3. Sur chacun, choisir **Mesure → Sandbox → Connexion**. Saisir l’App ID de votre application Sandbox. Saisir le secret de l’application, l’e-mail du compte et son mot de passe. La case de mémorisation est cochée. Les quatre valeurs sont enregistrées à la validation, même si le serveur refuse ensuite les accès. Corriger les champs et valider à nouveau si nécessaire.
4. Pour une nouvelle connexion, choisir le même serveur puis Connexion. Valider les champs préremplis. Utiliser **Code MFA** seulement si Rainbow le demande. Pas de SSO. La déconnexion conserve les champs. **Oublier les accès** efface le profil choisi sans fermer la session. Pour céder un appareil, se déconnecter, effacer les deux profils et supprimer les données de l’application après export.
5. Le coffre de l’application chiffre les données par AES-256-GCM, avec une clé Android Keystore différente pour chaque serveur, dans le stockage privé hors sauvegarde. Le SDK ALE gère ses propres données de session. Les codes MFA et les codes d’essai ne font pas partie du coffre. Un utilisateur ayant accès au téléphone déverrouillé peut réutiliser les identifiants. Verrouiller le téléphone en dehors des campagnes.

## Appel témoin avant déplacement

1. Sur la station, privilégier Ethernet ou un Wi-Fi stable indépendant du réseau LTE à tester. Brancher le chargeur. Sur le mobile, sélectionner la SIM privée pour les données et désactiver le Wi-Fi. Vérifier la route, le PLMN, l’EARFCN et le PCI dans Radio. Synchroniser les horloges.
2. Appuyer sur **Démarrer** sur les deux appareils. Sur la station, ouvrir **Mesure → Station fixe**, saisir l’e-mail du mobile et un code temporaire de six chiffres. Choisir 1 appel et 60 s, accepter la capture de test et appuyer sur **Armer**.
3. Sur le mobile, ouvrir **Mesure → Terrain**, saisir l’e-mail de la station et le même code. Choisir 1 appel et 60 s, accepter la capture et appuyer sur **Lancer**. Chaque essai porte un identifiant. La station vérifie l’identité du contact autorisé et le marqueur associé au code. Changer de code à chaque série.
4. Contrôler que la station décroche seule, que les deux appareils affichent le pilote reçu puis le WAV local. Laisser l’application visible. La mise en arrière-plan désarme la série. Ne pas prendre de deuxième appel. **Arrêter la série** interrompt la campagne.
5. Vérifier la fin effective sur les deux écrans. La limite saisie inclut la sonnerie. La demande de raccrochage part à 58 s pour un choix de 60 s. Une absence de réponse entraîne une demande d’arrêt vers 16 s. La station a son propre temporisateur local. La libération réelle dépend également du téléphone, du réseau et du serveur. Pour une contrainte à garantir côté PBX, prévoir aussi une temporisation réseau sur le poste de test.
6. Sur les deux postes, attendre la note locale et la fin d’écriture du WAV, arrêter la mesure, puis choisir **Rapports → Exporter ZIP · audio des appels appairés**. Choisir la bonne session, la plus récente en haut. Pour une analyse Linux facultative, copier les deux ZIP sur le PC en les distinguant, par exemple terrain.zip et station.zip. Les conserver dans un espace protégé. Les ZIP ne sont pas chiffrés.
7. Si l’essai témoin est concluant, réarmer les deux côtés pour le même nombre d’essais, de 1 à 100. Prévoir 10 s de repos entre essais sur le terrain. Chaque limite est comprise entre 30 et 60 s. L’armement expire après 2 h. Les essais courts livrent moins de phrases. Un appel de 60 s ne contient pas forcément les six extraits complets.

## Analyse combinée facultative sous Linux ou WSL2

Utiliser l’archive Linux livrée séparément avec la V2 pour obtenir un rapport commun aux deux téléphones. Environnement testé sur Linux x86-64 avec Python 3.12. Extraire cette archive dans le dossier utilisateur Linux. Placer les deux exports dans ce dossier. Sur Ubuntu 24.04, installer au besoin les prérequis.

```bash
sudo apt update
sudo apt install python3-venv python3-dev build-essential libsndfile1
bash lancer.sh terrain.zip station.zip -o resultats
```

Le premier lancement installe les dépendances Python depuis PyPI dans un environnement local et exécute un autotest. Il nécessite Internet. On peut préparer le PC à l’avance avec `bash lancer.sh` sans arguments. L’analyse ensuite est locale. Ouvrir `resultats/rapport.html` dans le navigateur, éventuellement imprimer en PDF paysage. Le fichier `resultats/mesures.csv` est au format UTF-8 séparé par des points-virgules. Choisir un dossier de sortie distinct par campagne. Pour rejouer l’autotest, utiliser `.venv/bin/python autotest.py`.

## Interpréter le rapport Linux facultatif

- **desc** désigne la parole émise par la station, enregistrée au mobile. **mont** désigne la parole émise par le mobile, enregistrée à la station. Les deux ZIP sont rapprochés par l’identifiant d’appel. Un seul ZIP permet déjà d’étudier la réception locale.
- Une séquence de quatre tonalités distincte selon le rôle précède les phrases. Les fichiers de référence WAV correspondent aux PCM inclus dans l’APK, générés en français par eSpeak NG. Ils sont indispensables à l’analyse. Les phrases commencent vers 4, 22 et 40 s en descente, 13, 31 et 49 s en montée. Le temps est relatif à l’activation audio locale.
- Le programme cherche la phrase par corrélation dans une marge de 1,8 s, puis sur l’enveloppe si nécessaire. Il utilise le port Python communautaire [visqol-python](https://pypi.org/project/visqol-python/) 3.8.0, mode parole mono 16 kHz avec modèle lattice. [Projet ViSQOL de Google](https://github.com/google/visqol). Ce pilote ne bénéficie d’aucune validation d’équivalence avec le binaire C++, POLQA ou un outil de recette commercial. Conserver les mêmes versions et les mêmes modèles pour comparer deux parcours.
- La note MOS-LQO estime la qualité d’écoute sur le segment reçu. La médiane résume les phrases exploitables. Le dixième percentile apparaît dès dix valeurs. Un silence total, une phrase incomplète ou non reconnue peuvent empêcher la notation. Examiner aussi ces absences, les échecs et les fins anticipées pour éviter un biais favorable. Un code de sortie 2 avec un rapport produit signale qu’aucun extrait n’a pu être noté.
- Le silence possible additionne les fenêtres de 10 ms où le niveau RMS de la référence dépasse 0,02 et celui de la réception reste sous 0,001, sur une pleine échelle de 1. Cette indication est sensible au niveau, à la synchronisation et au traitement audio. Elle ne permet pas de déduire une durée exacte de coupure réseau.
- La radio est celle du mobile. Les compteurs RTP viennent du récepteur de chaque sens. Les temps d’activation des deux terminaux peuvent différer. Examiner les âges de mesure dans le CSV. Le MOS ALE est une moyenne cumulée distincte du MOS-LQO. Une cellule vide signale une valeur manquante. Contrôler les changements de PCI avec les traces Baicells ou EPC.

## Limites et diagnostic

Le mode automatique concerne les appels Rainbow directs. Si le contact n’est pas reconnu, vérifier les annuaires des deux comptes. Sans décrochage, contrôler le serveur, le rôle, l’adresse, le code et la transmission du sujet d’appel par ALE. Si le pilote manque après environ 6,5 s de média, l’essai est interrompu. Vérifier la version sur les deux appareils et la présence du média. L’application s’appuie sur deux points d’intégration de WebRTC m146 spécifiques au SDK Rainbow 2.83.0. Leur fonctionnement sur le matériel et le réseau réels reste à valider avant la campagne de mesure.

En V2.7, sélectionner Production après déconnexion, utiliser les accès autorisés, activer **Poste à réponse automatique** et appeler un poste interne de test. L’usage en production peut être facturé. Confirmer le passage par la passerelle dans les traces. Un essai PBX collecte les mesures disponibles sans enregistrement de référence ni notation ViSQOL automatique. Le test Sandbox ne valide pas ce trajet.

Les enregistrements et les plans peuvent être sensibles. Utiliser des comptes de test autorisés et des terminaux dédiés. Les WAV sont enregistrés localement en mode appairé, après reconnaissance du pilote. Les ZIP peuvent aussi contenir le plan, la position et les notes. Ne pas saisir d’accès dans les champs libres. Supprimer les exports et les données de test selon les règles de conservation de l’entreprise.


## Interpréter les résultats

- Le CSV UTF-8 utilise le point-virgule et le point décimal. Les lignes MES représentent les mesures, EVT les événements et POINT les coordonnées en pourcentage du plan depuis le coin supérieur gauche. UTC et t_ms permettent une corrélation avec les journaux réseau. Synchroniser les horloges avant la campagne.
- Boucle nominale de 500 ms. Android décide de la fraîcheur radio. Une ligne ne correspond pas nécessairement à un nouveau relevé. La synthèse compte les horodatages radio distincts avec un âge maximal de 5 s. Le seuil de couverture RSRP est réglable, avec une valeur initiale de −105 dBm. Un changement de cellule reste à confirmer dans les traces Baicells ou EPC.
- MOS ALE moyen cumulé par appel, selon les relevés du SDK. La synthèse retient la dernière moyenne observée. Le numéro de relevé évite de surpondérer les valeurs répétées. La gigue RTP est distincte du délai moyen du tampon fourni par ALE. La perte RX vaut les pertes supplémentaires divisées par la somme des paquets reçus et perdus supplémentaires. Le masquage compare les écarts des compteurs concealedSamples et totalSamplesReceived. Les interruptions dépendent des compteurs implémentés par WebRTC. Aucun indicateur ne remplace une écoute de contrôle.
- Un tiret ou une cellule vide signifie que la donnée est indisponible. Des statistiques absentes ne signifient jamais zéro perte. Les indicateurs RX décrivent la réception locale. Pour étudier l’autre sens, collecter aussi au poste distant. Le PDF inclut jusqu’à 2 000 événements et le plan s’il contient des points. Le CSV conserve les lignes détaillées.

## Compilation et vérification

Utiliser JDK 21, Gradle 9.7.1, Android Gradle Plugin 9.4.0, Android SDK plateforme 37.0 et Build Tools 37.0.0. À la racine du dossier extrait, avec ANDROID_HOME configuré et les dépôts accessibles, exécuter `gradle testDebugUnitTest assembleDebug`. Pour une livraison interne durable, exécuter `gradle assembleRelease` puis signer l’APK avec la clé de l’entreprise. Aucun identifiant Rainbow n’est prérempli. La clé de signature privée, le secret et les mots de passe sont exclus. Changer de signature exige une désinstallation préalable si le nom du paquet reste identique.

Les essais Robolectric ciblent les API 34 et 36. Les contrôles V2.4 comprennent une simulation de deux correspondants, des essais de perte de confirmation, de doublons et de messages invalides, les trois modes de calcul et les interactions avec les interfaces de messagerie via des doubles de test. La version 2.3 a ajouté des tests du placement après zoom, des gestes de déplacement, des changements de cellule, du rattachement des notes au bon appel, de la lecture du ZIP de la station et du rapport sur un plan fictif. Ils couvrent l’ouverture des écrans, la session, les exports, le sélecteur, la boîte de connexion, le routage vers les deux serveurs sur un double de test, les cas sans radio, les calculs sur données synthétiques, le chargement de classes et l’initialisation hors ligne de Rainbow. Ils ne valident ni la connexion au tenant, ni les appels, ni les périphériques audio, ni la remontée du modem sur site.

Le SDK com.ale:rainbowsdk:2.83.0 déclare deux dépendances OTLite.sdk sans version exploitable dans son POM. Ce pilote exclut ces références, fournit les deux interfaces de conversion XMPP attendues et utilise com.google.capillary:lib-android:1.0.4. Faire valider les dépendances par ALE avant déploiement. L’accès aux statistiques détaillées utilise TelephonyMgr et la session WebRTC sous-jacente. Revérifier cet accès lors de toute mise à jour. Aucun service push n’est configuré.

## Intégration de la V2

Le build Android chaîne les callbacks publics setAudioBufferCallback et setPlaybackSamplesReadyCallback de JavaAudioDeviceModule.Builder dans le bytecode WebRTC livré à l’application. La classe TestAudio maintient les callbacks d’origine. Pendant un essai appairé, elle remplace le signal transmis par la référence et traite les échantillons de lecture. Cette intégration reste expérimentale et dépend de la construction du module audio par ALE. L’application ne déclenche pas le service d’enregistrement des appels ALE. Vérifier la compatibilité des versions et les conditions de distribution avant de diffuser hors du pilote.

Les tests locaux incluent une simulation du temporisateur de 58 s, le filtrage des appels, la vérification AES-GCM sur une clé de test, la détection du pilote et une boucle audio synthétique de 56 s dans chaque sens, avec export WAV. Le coffre matériel, le décrochage, la libération côté serveur, les traitements DSP et la remontée des mesures radio doivent être contrôlés sur les terminaux réels. Le composant d’analyse Linux est distribué séparément avec les références WAV.

## Moteur embarqué 2.1

Le moteur Java Speech adapte le mode parole de ViSQOL aux deux phrases du pilote. Il détecte l’extrait dans le WAV, aligne les enveloppes et ajuste le niveau RMS. Il compare les spectrogrammes sur 21 bandes avec un banc de filtres gammatone, une sélection de segments par programmation dynamique et un réalignement fin. La sélection des segments de parole et les coefficients ERB sont préétablis pour les références fixes. L’analyse d’enveloppe utilise une FFT avec remplissage à la puissance de deux supérieure. Ces adaptations peuvent créer des écarts sur des signaux différents. Ne pas remplacer un fichier PCM sans régénérer les données associées et les valeurs de référence de l’autotest.

LocalScore utilise les 84 caractéristiques spectrales et la valeur tau de 0,5 dans la signature predict du modèle lattice fourni par visqol-python 3.8.0. Le modèle est intégré au paquet et exécuté avec LiteRT 2.2.0. Les références et le modèle sont fournis, la compilation Android ne requiert pas Python. Pour régénérer les données fixes, exécuter reference.py depuis l’environnement de l’outil Linux 2.0. Les mentions d’origine et la licence Apache 2.0 se trouvent dans src/main/assets.

Le contrôle hors téléphone a comparé 12 extraits synthétiques, six en boucle PCM et six passés par Opus, avec un retard de 300 ms et une coupure de 600 ms sur l’un des extraits Opus. Le vecteur produit par Java a été injecté dans le modèle LiteRT sur Linux. Écart absolu inférieur à 0,001 avec les scores de l’outil Linux arrondis à trois décimales pour cet échantillon. Ce contrôle ne valide pas les bibliothèques natives du terminal, les temps de calcul sur Android, la route audio, les sessions ALE réelles ni l’équivalence avec le logiciel C++ de Google. Faire un autotest puis un appel témoin sur chaque couple de téléphones avant recette.
