# PureCast – automatické vydávání aktualizací

## Jak se aktualizace dostane do aplikace

Po sloučení změn aplikace do větve `main` se automaticky spustí workflow
`.github/workflows/android-release.yml`. Workflow nejprve ověří testy,
podepíše APK trvalým klíčem, ověří balíček a podpis a zveřejní GitHub Release
obsahující:

- `PureCast.apk`
- `PureCast.apk.sha256`
- `PureCast-update.json`

Vestavěný aktualizátor čte poslední stabilní GitHub Release. Není potřeba
vydávat tag ručně.

## Povinné verzování

Každá nová verze aplikace musí mít vyšší `versionCode` a nové `versionName`
v `app/build.gradle.kts`. Při každém dokončeném vývoji, který má být uživateli
dostupný přes aktualizátor, se obě hodnoty zvýší.

Pokud už vydání s daným `versionName` existuje, workflow jej znovu nepřepíše.
V souhrnu běhu uvede, že je potřeba zvýšit obě hodnoty.

## Trvalý podpisový klíč

V GitHub repozitáři `Admiral456/PureCast` musí být nastaveny následující
repository Actions secrets:

- `PURECAST_KEYSTORE_BASE64`
- `PURECAST_KEYSTORE_PASSWORD`
- `PURECAST_KEY_ALIAS`
- `PURECAST_KEY_PASSWORD`

Soukromý JKS klíč se nesmí ukládat do repozitáře. Workflow jej načte z Actions
secrets do dočasného souboru runneru, použije k podpisu APK a po skončení jobu
je runner odstraněn.

Při ztrátě tohoto klíče nebude možné vydávat aktualizace, které Android přijme
jako aktualizaci stejné instalace. Klíč proto musí mít bezpečnou offline zálohu.

## První přechod na trvalý podpis

Předchozí APK 0.38.0 bylo vytvořeno jako CI/testovací sestavení bez trvalého
vydavatelského klíče. Takové sestavení nelze zpětně propojit s novým soukromým
klíčem. Přechod na trvalý podpis proto vyžaduje jednorázovou čistou instalaci
prvního stabilního APK. Další vydání již budou mít stejný trvalý podpis a půjdou
instalovat přes vestavěný aktualizátor bez odinstalování aplikace.

## Ruční spuštění

Po přidání všech čtyř secrets lze workflow jednou ručně spustit v GitHubu:
Actions → PureCast automatic Android release → Run workflow (větev `main`).
Další vydání už spouští změny v aplikaci sloučené do `main`.
