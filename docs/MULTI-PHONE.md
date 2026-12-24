# Používání PureCast z více telefonů

PureCast se instaluje jako jedna samostatná Android aplikace z jediného APK. Není potřeba žádný doplňkový APK, samostatný receiver ani instalace na televizi.

PureCast používá jeden Android APK pro telefony Samsung, Xiaomi, Redmi i další kompatibilní Android zařízení. Pro sdílenou skupinu musí mít všechny telefony verzi 0.36.0 nebo novější; starší HTTP protokol se z bezpečnostních důvodů nepřijímá. Skupina funguje v jedné místní Wi-Fi síti nebo hotspotu telefonu, pokud nastavení dovoluje komunikaci mezi zařízeními.

## Aktuální chování

- Jeden telefon založí skupinu a stane se hostitelem.
- Hostitel předá ostatním HTTPS adresu ve tvaru `https://IP:PORT`, osmiznakový pozvánkový kód a 64znakový SHA-256 otisk certifikátu.
- Ostatní telefony zadají adresu, kód a přesný SHA-256 otisk certifikátu v sekci **Sdílená fronta**. Otisk je nutné ověřit přímo u hostitele nebo jiným důvěryhodným kanálem; nepřijímej neznámý otisk.
- Každý účastník může do společné fronty přidat vybrané fotografie a videa.
- Hostitel jako jediný může změnit pořadí, odebrat položky a spouštět přehrávání na vybrané DLNA televizi. Ovládací karta přehrávání zůstává viditelná i u média od jiného telefonu a umožňuje přechod na předchozí a další položku.
- Všichni připojení účastníci vidí stejný seznam a jeho stav se obnovuje přibližně každé dvě sekundy.

## Jak funguje přenos

Média se nekopírují na hostitelský telefon. Odesílající telefon vystaví přes svůj lokální HTTP server pouze konkrétní vybraný soubor. Každý odkaz na médium používá nepředvídatelný 256bitový náhodný token. Sdílená fronta předá hostiteli jeho název, MIME typ a časově omezenou URL. Hostitel pak pošle tuto URL přímo do DLNA televize.

Originální data zůstávají v odesílajícím telefonu. PureCast je nepřevádí ani nekomprimuje. Televize musí sama podporovat konkrétní kontejner, kodek, rozlišení, FPS a HDR formát.

## Podmínky a omezení

- Všechny telefony a TV musí být ve stejné důvěryhodné místní Wi-Fi síti nebo ve hotspotu hostitelského telefonu. Guest Wi-Fi, izolace klientů nebo omezení tetheringu v systému telefonu mohou spojení zablokovat.
- Samotná mobilní data LTE/5G bez společné místní sítě nestačí. Když hostitelský telefon zapne osobní hotspot a ostatní zařízení se k němu připojí, média se přenášejí místně přes hotspot, nikoli přes veřejný internet.
- Hostitelská aplikace musí zůstat spuštěná. Když Android ukončí proces hostitele, skupina skončí.
- Telefon, který přidal médium, musí zůstat dostupný, dokud se jeho položka přehrává. Force-stop, ukončení procesu nebo změna sítě může odkaz přerušit.
- Odkazy na média mají platnost šest hodin. Po vypršení je potřeba položku z telefonu znovu přidat.
- Skupina i fronta jsou pouze v paměti. Po ukončení hostitelské aplikace se relace neobnoví.
- Řízení sdílené fronty mezi telefony používá HTTPS s připnutým SHA-256 otiskem hostitelského certifikátu. Nesprávný nebo změněný otisk připojení odmítne.
- Samotný přenos médií do televizoru stále používá místní HTTP, protože některé DLNA televize a starší TV prohlížeče neumí bezpečně ověřit lokální certifikát. 256bitový token ztěžuje uhodnutí odkazu, ale nešifruje tento mediální přenos. Používej důvěryhodnou soukromou síť; na veřejné nebo nedůvěryhodné Wi-Fi PureCast nepoužívej.
- Sdílené přehrávání zatím ovládá hostitel přes DLNA. Prohlížeč televize nemá dálkové ovládání sdílené fronty.
- Párování QR kódem zatím není implementováno; adresa a kód se předávají ručně.
- Při explicitním odpojení účastníka hostitel zneplatní jeho token a odebere jeho položky z fronty.

