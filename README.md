# Taxi Preis Wien

Standort sehen, Ziel eintippen, Fahrpreis nach dem Wiener Taxitarif bekommen.
Mit Speicherfunktion: Zuhause, Arbeit, Favoriten und die letzten 10 Fahrten.

- **Android:** GitHub baut automatisch eine APK.
- **iPhone:** GitHub veröffentlicht automatisch die Web-App (GitHub Pages).

Beide nutzen denselben Code im Ordner `web/`.

## Einrichten (einmalig)

1. Neues Repository auf GitHub anlegen und den **gesamten Inhalt** dieses Ordners hochladen
   (auch den versteckten Ordner `.github`).
2. **Settings → Pages → Build and deployment → Source: „GitHub Actions“** auswählen.
3. **Actions**-Tab öffnen und beide Workflows einmal laufen lassen (passiert bei jedem Upload automatisch).

## Android-APK

Actions → „Android APK bauen“ → letzter Lauf → unten bei *Artifacts* **TaxiPreisWien-APK** herunterladen,
entpacken und `TaxiPreisWien.apk` installieren. Beim ersten Start Standort erlauben.

## iPhone

Actions → „iPhone Web-App veröffentlichen“ → Link öffnen
(`https://DEINNAME.github.io/REPONAME/`) in **Safari** → Teilen → **Zum Home-Bildschirm**.
Danach startet sie wie eine App, ohne Browserleiste. Gespeicherte Orte und Fahrten bleiben erhalten.

## Tarif ändern

In `web/index.html` ganz oben im Script beim Objekt `T` (Grundbetrag, km-Preise, Minutenpreis, Zuschläge).
Nach einer Änderung in `web/sw.js` die Zahl bei `CACHE = 'taxipreis-v1'` erhöhen, damit iPhones das Update laden.

## Dienste

Karte: CARTO / OpenStreetMap · Adresssuche: Nominatim · Route: OSRM – alle kostenlos, für viele Nutzer
später eigene bzw. bezahlte Server verwenden.
