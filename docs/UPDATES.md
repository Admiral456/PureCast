# PureCast — aktualizace aplikace

## Jak aktualizace funguje

PureCast kontroluje vydání na GitHub Releases při spuštění aplikace. Na kartě **Připojit → Aktualizace PureCast** je také možné kontrolu vyvolat ručně.

Když je dostupná novější verze:

1. Aplikace načte poslední veřejné GitHub Release a její aktualizační manifest.
2. Stáhne APK do soukromé cache aplikace.
3. Ověří SHA-256 součet staženého souboru.
4. Ověří identifikátor balíčku, číslo verze a podpisový certifikát APK proti právě nainstalované aplikaci.
5. Teprve po úspěšném ověření předá APK instalačnímu programu Androidu.

Android zobrazí vlastní potvrzovací dialog. PureCast neobchází systémový instalátor a neumí instalovat aktualizace potichu. Při prvním použití může Android požádat o jednorázové povolení **Instalovat neznámé aplikace** pro PureCast; každou instalaci uživatel stále potvrzuje.

Aktualizace se distribuují jako GitHub Release s těmito soubory:

- `PureCast.apk` — podepsaná instalační APK.
- `PureCast.apk.sha256` — SHA-256 kontrolní součet.
- `PureCast-update.json` — identifikátor aplikace, versionCode, versionName a názvy souborů.

Kontrola používá GitHub API `/repos/Admiral456/PureCast/releases/latest`. Uživatelé tak nedostávají náhodné artefakty z CI, které mohou po čase vypršet.

## Proč je nutný trvalý podpisový klíč

Android dovolí nainstalovat aktualizaci přes existující aplikaci jen tehdy, když nová APK používá odpovídající podpisový klíč. Starší PureCast CI artefakty se podepisovaly dočasným debug klíčem vytvořeným na konkrétním GitHub runneru. Tento privátní klíč se neuchovával, takže z něj nelze podepisovat budoucí aktualizace.

Od verze 0.37.0 je připravené trvalé podepisování přes vlastní keystore. Release workflow bez správných GitHub Secrets záměrně skončí chybou a nevydá APK podepsanou dočasným debug klíčem.

### Jednorázové vytvoření klíče

1. Na počítači s JDK 17 nebo novějším spusť v kořeni repozitáře:

   ```bash
   bash scripts/create_release_keystore.sh
   ```

2. Zadej bezpečné heslo keystore. Až se keytool zeptá na heslo privátního klíče, stiskni Enter, aby použil stejné heslo.

Na Windows můžeš místo Bash skriptu použít PowerShell:

```powershell
keytool -genkeypair -v -keystore purecast-release.jks -storetype JKS -alias purecast-release -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=PureCast Android Release"
[Convert]::ToBase64String([IO.File]::ReadAllBytes("purecast-release.jks")) | Set-Content -NoNewline "purecast-release.jks.base64.txt"
```

3. Skript vytvoří:
   - `purecast-release.jks` — privátní podpisový klíč.
   - `purecast-release.jks.base64.txt` — Base64 obsah pro GitHub Secret.

4. V GitHub repozitáři otevři **Settings → Secrets and variables → Actions → New repository secret** a vytvoř tyto čtyři secrets:

   | Název secretu | Hodnota |
   |---|---|
   | `PURECAST_KEYSTORE_BASE64` | celý obsah souboru `purecast-release.jks.base64.txt` |
   | `PURECAST_KEYSTORE_PASSWORD` | heslo keystore |
   | `PURECAST_KEY_ALIAS` | `purecast-release` |
   | `PURECAST_KEY_PASSWORD` | heslo privátního klíče (v tomto postupu stejné jako keystore heslo) |

5. Uchovej originální `.jks` soubor a hesla na bezpečném offline místě. Neodesílej je do chatu, nedávej je do repozitáře ani do běžného ZIP archivu projektu. Nikdy neztrať tento klíč — bez něj už nepůjde podepisovat kompatibilní aktualizace.

Soubory `*.jks`, `*.keystore` a `*.base64.txt` jsou v `.gitignore`.

## Vydání nové verze

1. Zvyš `versionCode` a `versionName` v `app/build.gradle.kts`. `versionCode` musí s každým vydáním růst.
2. Název tagu musí odpovídat verzi, například `v0.37.0`.
3. Po sloučení do `main` a ověření změn vytvoř a odešli tag. Release workflow odmítne tag, jehož commit ještě není součástí `main`:

   ```bash
   git tag v0.37.0
   git push origin v0.37.0
   ```

4. Workflow **PureCast signed Android release** načte podpisový klíč z GitHub Secrets, spustí unit testy, sestaví a ověří APK, vygeneruje SHA-256 a manifest a vytvoří GitHub Release.

Pokud secrets chybí, release se nevydá. Běžné CI větve dál používají debug podpis jen pro testovací APK; tyto artefakty nejsou určeny pro aktualizaci stabilní instalace.

## Důležitá jednorázová migrace

Jestli máš v telefonu APK staženou ze staršího CI, její dočasný podpisový klíč není možné znovu použít. První instalaci trvale podepsaného PureCastu proto bude nutné provést jednou ručně (odinstalovat starou dočasně podepsanou verzi a nainstalovat první stabilně podepsané vydání). Tato jednorázová výměna podpisu je omezení Androidu, nikoli aktualizační aplikace.

Po instalaci první stabilně podepsané verze budou následující vydání používat stejný klíč a půjdou instalovat přes stávající aplikaci bez odinstalování. Android při kompatibilním podpisu zachová data aplikace.

## Bezpečnostní kontroly a omezení

- Přenos manifestu, kontrolního součtu i APK probíhá přes HTTPS z GitHubu.
- Před instalací se ověřuje SHA-256, package name, versionCode, versionName a podpisový certifikát.
- Při neshodném podpisu nebo kontrolním součtu je APK odmítnuta.
- Aktualizátor neumožňuje downgrade.
- Instalaci vždy dokončuje systémový instalační program Androidu a vyžaduje potvrzení uživatele.
- Release podpisový klíč se nikdy nestahuje do aplikace.
- Změna podpisového klíče vyžaduje samostatný plán migrace; automatická rotace podpisu zatím není podporována.
