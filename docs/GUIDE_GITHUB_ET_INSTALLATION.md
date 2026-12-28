# Guide complet étape par étape : GitHub Actions, Signature APK et Installation

Ce guide est rédigé pour une utilisation simple sur Windows (PowerShell), même si tu débutes avec GitHub.

---

## Étape 1 — Décompresser le projet sur ton PC
1. Télécharge l'archive `CompteurDeVitesseEnVoiture-Android.zip`.
2. Fais un clic droit dessus → **Extraire tout…** vers un dossier simple, par exemple :
   `C:\Users\TonNom\Documents\CompteurDeVitesseEnVoiture`
3. Ouvre ce dossier et vérifie que tu vois **directement** les fichiers `build.gradle.kts`, `settings.gradle.kts`, le dossier `app` et le dossier `.github`.
   *(Si tu vois un sous-dossier `CompteurDeVitesseEnVoiture` à l'intérieur, déplace son contenu d'un cran vers le haut.)*

---

## Étape 2 — Créer une clé de signature dédiée (à ne JAMAIS mettre sur GitHub)
Cette clé garantit que tu pourras toujours installer les futures mises à jour par-dessus l'ancienne version.

1. Ouvre **PowerShell** (menu Démarrer → tape `PowerShell` → Entrée).
2. Crée un dossier séparé pour la clé et génère-la :
   ```powershell
   mkdir "$HOME\Documents\CompteurAuto-Keystore"
   cd "$HOME\Documents\CompteurAuto-Keystore"
   keytool -genkeypair -v -keystore compteur-release.keystore -alias compteur -keyalg RSA -keysize 2048 -validity 10000
   ```
3. Choisis un mot de passe sans espaces et note-le précieusement (rien ne s'affiche quand tu le tapes, c'est normal).
4. Remplis les questions (prénom, pays `CH` ou `FR`, etc.), tape `oui` pour confirmer, puis appuie sur **Entrée** quand `keytool` demande le mot de passe de la clé (pour garder le même mot de passe).
5. Convertis la clé en texte Base64 et copie-la automatiquement dans le presse-papiers :
   ```powershell
   $b64 = [Convert]::ToBase64String([IO.File]::ReadAllBytes("$PWD\compteur-release.keystore"))
   Set-Clipboard -Value $b64
   "Longueur : $($b64.Length) caractères | Début : $($b64.Substring(0, 12))"
   ```
   **Vérification :** PowerShell doit afficher environ 3 000 à 4 000 caractères commençant par `MII...`.

---

## Étape 3 — Créer un nouveau dépôt (Repository) sur GitHub
1. Connecte-toi sur [github.com](https://github.com).
2. Clique sur le bouton **+** en haut à droite → **New repository**.
3. **Repository name** : `compteur-vitesse-voiture`
4. Sélectionne **Private** (pour garder ton dépôt personnel privé).
5. **Ne coche aucune case** (*Add a README*, *.gitignore* et *license* doivent rester décochés).
6. Clique sur **Create repository**.
7. Copie l'adresse HTTPS affichée, qui ressemble à :
   `https://github.com/TON_PSEUDO/compteur-vitesse-voiture.git`

---

## Étape 4 — Enregistrer les 4 secrets de signature dans GitHub
1. Dans ton dépôt GitHub, clique sur l'onglet **Settings** (en haut).
2. Dans le menu de gauche : **Secrets and variables** → **Actions**.
3. Clique sur **New repository secret** pour ajouter chacun de ces **4 secrets** (respecte exactement les MAJUSCULES) :
   - **Name :** `KEYSTORE_BASE64` → **Secret :** fais `Ctrl+V` (la chaîne copiée à l'étape 2) → **Add secret**.
   - **Name :** `KEYSTORE_PASSWORD` → **Secret :** ton mot de passe choisi à l'étape 2 → **Add secret**.
   - **Name :** `KEY_ALIAS` → **Secret :** `compteur` → **Add secret**.
   - **Name :** `KEY_PASSWORD` → **Secret :** le même mot de passe → **Add secret**.

---

## Étape 5 — Envoyer le code sur GitHub
Dans **PowerShell**, exécute ces commandes une par une (en remplaçant `TON_PSEUDO` par ton vrai identifiant GitHub) :
```powershell
cd "$HOME\Documents\CompteurDeVitesseEnVoiture"
git init
git branch -M main
git add .
git commit -m "Version initiale Compteur de vitesse en voiture"
git remote add origin https://github.com/TON_PSEUDO/compteur-vitesse-voiture.git
git push -u origin main
```

---

## Étape 6 — Télécharger l'APK compilé et signé
1. Sur ta page GitHub, ouvre l'onglet **Actions**.
2. Tu vois le workflow **Build & Sign Compteur de vitesse APK** tourner (pastille jaune pendant 3 à 5 minutes).
   - Il lance d'abord les tests unitaires automatiques (vitesse, odomètre à 10 m près, baromètre/GPS, économie batterie).
   - Il compile et signe ensuite l'APK Release avec tes secrets.
3. Quand la pastille devient **verte**, clique sur le nom du workflow, descends tout en bas dans **Artifacts** et télécharge `CompteurDeVitesseEnVoiture-v1.0.x.apk` (décompresse le `.zip` pour obtenir le `.apk`).
4. **Astuce pratique pour télécharger directement sur ton téléphone (sans `.zip`) :**
   ```powershell
   git tag v1.0.0
   git push origin v1.0.0
   ```
   GitHub créera automatiquement une page **Releases** (colonne de droite du dépôt) contenant directement le fichier `.apk`.

---

## Étape 7 — Installer l'APK et régler ton téléphone Android
1. Transfère le fichier `.apk` sur ton téléphone (ou télécharge-le depuis GitHub Releases).
2. Touche le fichier `.apk` pour l'installer (autorise « Installer des applis inconnues » si Android le demande).
3. Ouvre **Compteur de vitesse en voiture** et touche **DÉMARRER** pour accorder la localisation précise et les notifications.
4. **Pour le suivi écran éteint et les 9 heures d'autonomie :**
   - Ouvre **Paramètres Android → Applications → Compteur de vitesse en voiture → Autorisations → Localisation** → choisis **Toujours autoriser**.
   - Ouvre **Paramètres Android → Applications → Compteur de vitesse en voiture → Batterie** → choisis **Non restreinte**.

---

## Étape 8 — Activer l'application sur Android Auto (manipulation unique)
Par défaut, Android Auto masque les applications installées manuellement en dehors du Play Store. Pour afficher **Compteur de vitesse en voiture** sur l'écran de ta voiture :
1. Sur ton téléphone, ouvre **Paramètres Android → Appareils connectés → Préférences de connexion → Android Auto** (ou cherche **Android Auto** dans les Paramètres).
2. Descends tout en bas et touche **10 fois de suite** sur **Version** jusqu'à ce qu'un message te demande d'activer le mode développeur → accepte (**OK**).
3. Touche le menu **⋮** (trois points en haut à droite) → **Paramètres développeur**.
4. Descends et coche **Sources inconnues**.
5. Branche ton téléphone à la voiture (ou connecte Android Auto sans fil) : **Compteur de vitesse en voiture** apparaît maintenant dans le lanceur Android Auto avec son grand compteur numérique, la distance à 10 m près, l'altitude et les boutons **Pause / Démarrer** et **RAZ**.
