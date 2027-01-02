# Changelog (Deutsch)

## [1.16.19] - 2027-01-02
- **1-Tap Playlist-Bundle im Verlauf**: Bündele erkannte Club-Tracks der letzten Session oder Favoriten direkt als Player-Queue, Universal-Link oder `.m3u8`/`.csv`-Export.
- **Unified Search & Flip (Web & Extension v1.0.10)**: Direkte Titelsuche im Web-Konverter (inkl. 30s-Hörprobe), Extension-Popup, `sf`-Adresszeile oder per `Alt+Shift+F`.

## [1.16.18] - 2027-01-01
- **Promo-Smart-Links & treffsicheres Matching**: Promo- und Universal-Musiklinks (`lnk.to`, `ffm.to`, `song.link` u. a.) werden jetzt direkt weitergeleitet; verbesserte Songlängen-Prüfung und Katalog-Fallbacks verhindern falsche Kurz-Versionen oder fehlende Neuerscheinungen.
- **Direkter `.zip`-Playlist-Import & anpassbare Schnellauswahl**: Exportierte `.zip`-Musikarchive lassen sich direkt ohne vorheriges Entpacken importieren, und die angezeigten Dienste in der Schnellauswahl sind nun frei filterbar.
- **Browser-Extension v1.0.9**: Schließt leere Weiterleitungs-Tabs nach dem Start der Desktop-Musik-App automatisch und wählt passende Desktop-Links je nach System.

## [1.16.17] - 2026-12-31
- **Regionale Storefront-Erkennung & Transliterations-Matching**: Ländererkennung priorisiert nun SIM- und Mobilfunk-Land vor der Systemsprache für treffsichere regionale Katalogabfragen, ergänzt um fehlertolerantes phonetisches Transliterations-Matching in App und Playlist-Konvertierung.
- **Unterstützung für Open-Source-Player Meld**: Automatische Player-Erkennung und direkte 0-Klick-Übergabe für den freien YouTube-Music-Client Meld (`com.meld.app`) ergänzt.

## [1.16.16] - 2026-12-29
- **Playlist-Teilen-Links & saubere Link-Normalisierung**: `/playlist/`-Teilen-Seiten wiederhergestellt, Zusatzparameter aus Watch-Links bereinigt und verhindert, dass `?si=`-Teilen-Parameter Album-IDs überschreiben.
- **Weiterleitungs-Schutz & stabile Musikerkennung**: Mehrstufige Redirect-Prüfung bei Server-Abfragen gehärtet und Sitzungs-Speicherung samt Timeout ergänzt, damit die Offline-Erkennungswarteschlange nie blockiert.

## [1.16.15] - 2026-12-28
- **Schnellerer Hi-Res-Katalog-Fallback & Künstler-Auflösung**: Veraltete Such-Weiterleitungen entfernt, abgewiesene Katalog-Endpunkte über Titel-, Album- und Künstlerabfragen hinweg zwischengespeichert und Beziehungsparameter korrigiert, damit der dienstübergreifende Fallback ohne Zeitüberschreitung auflöst.
- **Verlaufs-Abgleich nach Backup-Import & Textschärfung**: Asynchronen Verlaufsabgleich nach lokalem Backup-Import vervollständigt und lokalisierte Beschreibungen für die Musikerkennung geschärft.

## [1.16.14] - 2026-12-23
- **Matching-, Filter- & Backup-Härtung**: Wortgrenzen im optionalen Playlist-AI-/Ghost-Filter korrigiert (Titel mit `"Studio"`/`"Audio"` bleiben unberührt), Remix-/Sped-Up-Schutz auch bei Titeln mit `"Flip"`/`"Cover"` erhalten, exakten Pfad-/Query-Abgleich in der Versionsauswahl ergänzt, Shortlink-Redirect-Prüfung & Tidal-Thread-Safety gehärtet und `.songflip`-Backup-Importe auf `O(N)` beschleunigt.
- **Plattform-Lifecycle, Upgrades & Browser-Extension v1.0.8**: `14s`-Watchdog-Timeout und Sandbox-Telemetrie-Schutz in der Share Extension ergänzt, native Angebotscodes in den App-Einstellungen verlinkt, Serverzeit-Schutz für das Gratis-Erkennungskontingent, Sperrbildschirm-Handling für Schnellkacheln sowie `spotify-alternate.app.link` & `amazon.*/music` inklusive MV3-Race-Fixes in Browser-Extension v1.0.8 umgesetzt.

## [1.16.13] - 2026-12-22
- **Erweiterte Kurzlinks & JSON-Playlist-Import**: App-Link-Kurzlinks werden vor der Auflösung entpackt, nicht abspielbare Navigationsseiten frühzeitig abgefangen und strukturierte JSON-Exporte mit Künstlerlisten/Album-Objekten importiert.
- **Gehärtete Anmeldung, Versionsauswahl & Feedback**: Rücksprung-Prüfung nach RFC 3986 sowie kryptografische Zufallswerte ergänzt, Versionsauswahl bei offenen Titeln korrigiert und Review-Timing verfeinert.

## [1.16.12] - 2026-12-21
- **Zuverlässiges Öffnen gespeicherter Mediathek-Playlists**: Behebt das 1-Tipp-Öffnen neu exportierter privater Mediathek-Playlists, sodass diese ohne Katalog-Fehlermeldung direkt im Musik-Player geladen und geöffnet werden.
- **Garantierte Vorbereitung für Teilen-Links & QR-Codes**: Ergänzt automatische Hintergrund-Vorbereitung mit öffentlichem Cache-Fallback in Verlauf, Suche, Musikerkennung, QR-Dialogen und Teilen-Menüs, damit geteilte `/s/...`-Seiten sofort beim ersten Aufruf laden.

## [1.16.11] - 2026-12-21
- **Ausfallsichere Multi-Source-Auflösung**: Erweiterter Katalog- und Playlist-Abgleich mit mehrstufigem ISRC-Abgleich, gebündelter Katalogsuche und automatischen Web-Fallbacks für unterbrechungsfreie Konvertierungen.
- **Smartere Playlist-Kontrolle & schnelleres Öffnen**: Neuer optionaler Ambient-Filter mit Treffer-Status pro Titel und 1-Tipp-Versionswechsel in Playlists, kombiniert mit verzögerungsfreien Ansichtenwechseln und schnellerer Link-Auflösung.

## [1.16.10] - 2026-12-20
- **Zuverlässigere Playlist-Teilen-Links & Verlauf**: Geteilte Playlist-Links aus Verlauf, Zwischenablage und Schnellauswahl nutzen durchgehend die einheitliche 16-stellige Kurz-ID inklusive automatischer Hintergrund-Vorbereitung.
- **Stabilerer Mediathek-Export & Darstellung**: Behebt einen Anmelde-Hänger im Browser-Tab, sorgt für sofortiges Öffnen der Playlist-Ansicht beim ersten Tippen und verhindert abgeschnittene Aktionsschaltflächen auf kompakten Bildschirmen.

## [1.16.9] - 2026-12-19
- **Direkter Playlist-Export in die Mediathek**: Speichere konvertierte Playlists bei unterstützten Musikdiensten direkt als eigene Playlist in deiner persönlichen Mediathek und öffne sie mit einem Tipp.
- **Lokal verschlüsselte Dienst-Verbindungen**: Verknüpfe unterstützte Musikdienste ausschließlich lokal verschlüsselt auf deinem Gerät ohne Server-Speicherung von Zugangsdaten – jederzeit per 1-Tipp in den Einstellungen trennbar.

## [1.16.8] - 2026-12-19
- **Dienst-Auswahl auf Playlist-Seiten & ISRC-Abgleich**: Empfänger geteilter Playlist-Seiten können direkt ihren eigenen Musikdienst auswählen; zudem bevorzugt die Zuordnung exakte ISRC-Kennungen vor der Titelsuche.
- **Weitere Playlist-Quellen & XML/JSON-Dateiimport**: Zusätzliche öffentliche Hi-Res- und Set-Playlists werden direkt konvertiert; lokal lassen sich nun auch `.xml`- und `.json`-Mediathek-Exporte importieren.

## [1.16.7] - 2026-12-18
- **Kaltstart-Track-Recovery & Playlist-Kurzlink-Routing**: Automatische Wiederherstellung über den Eltern-Album-Link ergänzt, falls ein kalt gestarteter Musik-Player einen Einzelsong-Deeplink verwirft; zudem werden entpackte Playlist-Kurzlinks sauber an die Konvertierung übergeben.
- **Robustere On-Device-Metadaten & Slug-Fallbacks**: Titel- und Künstler-Extraktion auf OpenGraph-Fallbacks umgestellt, Album-/Track-Slug-Fallbacks im Katalog-Resolver gehärtet und UUID-Segmente bei Podcast-Such-Fallbacks übersprungen.

## [1.16.6] - 2026-12-17
- **Direkter Web-Player-Fallback & Track-Parameter**: Browser-Fallbacks und Teilen-Links öffnen ohne installierte App direkt abspielbare Web-Player-Seiten; zudem werden `?track=`-Album-Links als Einzelsongs erkannt.
- **Stabiler Hintergrund-Start & direkte Gutschein-Eingabe**: Hintergrund-Weiterleitungen laufen in einer isolierten Task ohne Fokusverlust bei verzögerten Player-Starts; Meilenstein-Banner öffnen direkt das Gutschein-Feld.

## [1.16.5] - 2026-12-17
- **Portables lokales Backup (`.songflip`)**: Exportiere und importiere Verlauf, Favoriten und Player-Einstellungen als portable JSON-Datei ohne Konto – mit Größen-/URL-Prüfung und duplikatfreiem Abgleich.
- **Hörproben in der Versionsauswahl & erweiterte Player-Erkennung**: Spiele 30-Sekunden-Hörproben inklusive Track-Dauer direkt beim Versionswechsel ab, ergänzt durch erweiterte Erkennung alternativer Musik-Player und gemeinsame Keychain-Speicherung für Extension-Tokens.

## [1.16.4] - 2026-12-16
- **Regionales Playlist-Matching & direkte Titel-Wiedergabe**: Katalogabgleich für regionale und Live-Aufnahmen bei Playlist-Konvertierungen verbessert, den primären Öffnen-Button für Dienste ohne externe Playlist-Warteschlange wiederhergestellt und gefundene Titel in der Playlist-Ansicht direkt per Tipp abspielbar gemacht.
- **Playlist-Dialog & Startbildschirm-Suchfeld**: Sichtbare Titel-Liste im Playlist-Dialog vergrößert, abgeschnittene Hinweistexte behoben und den Platzhaltertext im Startbildschirm-Suchfeld neben den Aktionsbuttons vollständig lesbar gehalten.

## [1.16.3] - 2026-12-15
- **Erweiterte Künstler-Link-Auflösung & Link-Vorprüfung**: Direkte Erkennung und Normalisierung lokalisierter `/interpreter/`-Künstlerprofile ergänzt, nicht abspielbare Download- und Kontoseiten sauber vor der Serverabfrage abgewiesen sowie automatische Wiederholung beim Abruf von Katalog-Zugangstokens hinzugefügt.
- **Reduzierter Speicherbedarf & schnellerer Integritäts-Warmup**: Überdimensionierte Adaptive-Icon-Ebenen durch dichteoptimierte Grafiken ersetzt, den Arbeitsspeicher-Cache für Album-Cover begrenzt und beim Wechsel in den Hintergrund automatisch geleert, die Release-Code-Optimierung verschlankt sowie die Integritätsprüfung asynchron beim App-Start vorbereitet.

## [1.16.2] - 2026-12-14
- **Direkte Song-Übergabe & Sofort-Wiedergabe bei Such-Fallbacks**: Verifizierte Direkt-Links für exakte Song-Treffer inklusive Track-Parametern priorisiert und Such-Fallbacks direkt über die native In-App-Such- und Wiedergabefunktion gestartet, statt auf dem Startbildschirm des Players zu landen.
- **Erweiterte Player-Erkennung & Cache-Selbstheilung**: Automatische Erkennung vorinstallierter Hersteller-App-Varianten sowie Selbstheilung bereits zwischengespeicherter Such-Links ergänzt.

## [1.16.1] - 2026-12-14
- **Automatischer Freischaltungs-Abgleich & klarere Rückmeldungen**: Automatische Synchronisierung des Freischaltungsstatus nach kurzzeitigen Verbindungs- oder Abrechnungsunterbrechungen ergänzt, damit abgeschlossene Käufe sofort aktiv werden, inklusive verständlicher Hinweise bei nicht verfügbarer Store-Abrechnung.
- **Erweiterte Link- & Kurzlink-Erkennung im Web-Konverter**: Unterstützung für weitere Kurzlinks, Podcast-Dienste und Desktop-URIs im Web-Konverter ergänzt, angehängte Satzzeichen aus Chat-Nachrichten automatisch bereinigt und präzisere Hinweise bei regionalen Diensten oder reinen Suchbegriffen hinzugefügt.

## [1.16.0] - 2026-12-13
- **Einheitliches Dark-First-Design & Vektor-Dienstsymbole**: Neuinstallationen starten nun standardmäßig im dunklen Night-Slate- und Smaragd-Farbschema passend zum Web-Auftritt; generische Platzhalter-Symbole in der Ziel-Auswahl und im Teilen-Menü wurden durch gestochen scharfe, mehrfarbige Vektor-Icons ersetzt.
- **Aufgeräumter Startbildschirm & letzte Songs mit Cover**: Kompakte Kopfzeile vereinheitlicht, verschachtelte Kartenrahmen entfernt, installierte Musik-Player mit ausklappbarer Dienstliste nach oben sortiert, aktive Statusanzeigen zusammengeführt und zuletzt umgewandelte Titel direkt auf dem Startbildschirm mit Album-Cover und Quell-zu-Ziel-Pfad ergänzt.
- **Größere Tippflächen & einklappbare Kurzanleitung**: Bedien-, Favoriten- und Schließen-Schaltflächen für komfortable Einhandbedienung vergrößert, verschachtelte Klickflächen im Verlauf bereinigt und die Kurzanleitung bei vorhandenem Verlauf automatisch eingeklappt.

## [1.15.22] - 2026-12-11
- **Zuverlässiger Offline-Cache & Datenschutz-Steuerung**: Lokalen Offline-Cache-Fallback direkt in die Live-Auflösung eingebunden und eingehende Tracking-Parameter normalisiert, Zwischenablage-Erkennung strikt an die Nutzereinstellung gekoppelt sowie einen Schalter zum Abschalten anonymer Diagnosedaten ergänzt.
- **Server-Cache-Integrität & Inline-QR-Codes**: QR-Codes auf Teilen-Seiten als direkte Vektorgrafik ohne Drittanbieter-Anfragen eingebettet, Selbstheilung gegen verwaiste Einträge gehärtet, Platzhalter-Caching bei fehlgeschlagenen Podcast-Abfragen verhindert sowie Subnetz-Hashing und Rate-Limits ergänzt.
- **Desktop-Browser-Erweiterung (v1.0.4) & Open-Source-Isolation**: Fallback beim Start lokaler Desktop-Protokolle, Hörbuch-Schutz im Kontextmenü, lokalen Verlaufsabgleich vor Netzwerkanfragen, strikte Domain-Prüfung sowie saubere Entkopplung unkonfigurierter Open-Source-Builds ergänzt.

## [1.15.21] - 2026-12-09
- **Local-First Offline-Cache & Resolver-Härtung**: Offline-Fallback auf den lokalen Cache ergänzt, internationale Diakritika- und Einzelwort-Erkennung verfeinert, Playlist-Dateiimporte vor UTF-8-BOM und Titeltrennungs-Fehlern geschützt sowie parallele Katalogabfragen mit Timeouts abgesichert.
- **Mobile Barrierefreiheit, UI & Übersetzungen**: Kontrast und „Bewegung reduzieren“-Unterstützung in mobilen Dialogen verbessert, Eingabestatus über Drehungen hinweg erhalten, fehlende Übersetzungen synchronisiert und unerwünschte Kaufhinweise bei deaktivierten Store-Käufen unterbunden.
- **Browser-Extension (v1.0.3), Backend & Web-Konverter**: Optionale Host-Berechtigungen und regionale Such-Lokalisierung in der Extension erweitert, 30-Tage-TTL im Server-Cache aktiviert, Video-Playlist-Paginierung bis 200 Titel ergänzt sowie Rate-Limit- und Offline-Handling im Web-Konverter gehärtet.

## [1.15.20] - 2026-12-07
- **Hilfreiche Ausweichwege bei Fehlern**: Direkte Titel-/Lyrics-Suche nach erfolgloser Musikerkennung, direkter Datei-Import-Hinweis bei nicht unterstützten Playlist-Links sowie Such-Fallback, falls ein Link nicht direkt geöffnet werden kann.

## [1.15.19] - 2026-12-03
- **Stabilität & Oberflächen-Feinschliff**: Hinweise bei Nutzungslimits verfeinert, Einstellungen und Verlaufsmenüs gestrafft sowie allgemeine Stabilitätsverbesserungen umgesetzt.

## [1.15.18] - 2026-12-01
- **Zuverlässiger Kaltstart & Folgetitel-Wechsel in Tidal**: Tidal-Aufrufe nutzen nun direkte kanonische Track-, Album- und Künstler-Links ohne Fenster-Reset oder Fokus-Unterbrechung, sodass Songs sowohl beim frischen App-Start als auch bei laufender Wiedergabe sofort beim ersten Tippen öffnen.
- **Regionale Verfügbarkeitsprüfung für Tidal**: Länderbezogene Katalogprüfung ergänzt, damit regional gesperrte Versionen automatisch durch abspielbare Titel ersetzt werden.

## [1.15.17] - 2026-12-01
- **Nahtloser Titelwechsel in Tidal**: Direkte Tidal-Aufrufe nutzen nun kanonische HTTPS-App-Links mit Fenster-Aktualisierung, damit Folgetitel auch bei bereits im Hintergrund laufender Tidal-App zuverlässig öffnen.
- **Erweiterte Link-Auflösung & Kauf-Wiederherstellung**: Unterstützung für `/song/`-Erkennungslinks mit Metadaten-Prüfung sowie automatische Wiederherstellung bereits erworbener Freischaltungen ergänzt.

## [1.15.16] - 2026-12-01
- **Direktes Öffnen in Tidal**: Katalog-Brücke und servergestützte Auflösung für Tidal-Ziele erweitert sowie direkte App-Suche ergänzt, damit Songs direkt in der Tidal-App statt im Browser öffnen.
- **Kalibrierte Musikerkennung**: Mikrofon-Pegel für leisere Lautsprecher optimiert und Signalprüfung geglättet, sodass ruhige Passagen keine falschen Abstandshinweise auslösen.

## [1.15.15] - 2026-12-01
- **Stabilität beim Unicode-Titel- und Künstler-Abgleich**: Reguläre Zeichenklassen bei der Token-Normalisierung, Künstler-Erkennung, Such-Deduplizierung und Playlist-Duplikatfilterung durch direkte Zeichenklassifizierung ersetzt, um internationale Titel und Ziffern zuverlässig zu verarbeiten.

## [1.15.14] - 2026-11-30
- **Schnellere Katalog-Brücke & präzises Timeout-Verhalten**: Parallele Abfrage von Apple-Music- und Deezer-Katalogen für Spotify-Ziele ergänzt sowie verhindert, dass langsame Antworten bei bestehender Verbindung fälschlich den Offline-Wartedialog auslösen.

## [1.15.13] - 2026-11-30
- **Direkte Spotify-Treffer aus SoundCloud- & Indie-Quellen**: Plattformübergreifende Katalog-Brücke für Spotify-Ziele ergänzt, sodass geteilte Links von Quellen ohne direkten Index-Eintrag direkt zu abspielbaren Spotify-Titeln und -Alben statt nur zur Suche aufgelöst werden.

## [1.15.12] - 2026-11-30
- **Direktes Öffnen in der Quell-App bei Pause**: Ist die Link-Konvertierung pausiert, werden eingehende Links nun direkt an die installierte Quell-Streaming-App durchgereicht statt in den Webbrowser; der Browser dient nur noch als Fallback, falls keine native App verfügbar ist.

## [1.15.11] - 2026-11-29
- **SoundCloud App-Links & Kurz-Links**: SoundCloud-Weiterleitungen nutzen nun standardmäßige HTTPS-App-Links für zuverlässiges Laden im Ziel-Player; die Auflösung von `on.soundcloud.com` und dynamischen Kurz-Links wurde gegen vorzeitigen Abbruch und Cache-Vergiftung gehärtet.
- **Schnellwähler beim Teilen aus dem Standard-Player**: Wird ein Link direkt aus dem eigenen Standard-Player geteilt, öffnet sich nun automatisch die Ziel-Auswahl für einen anderen Streaming-Dienst statt eines Rücksprungs.
- **Transparenter Such-Hinweis**: Greift mangels Direkttreffer automatisch die Katalogsuche auf der Zielplattform, informiert ein klarer lokalisierter Hinweis darüber.
- **Resilienz & Speicher-Sicherheit**: Progressive Abkühlzeiten und URL-Slug-Fallbacks bei Metadaten-Endpunkten ergänzt sowie lokale Token-Verschlüsselung nach Fail-Closed-Prinzip durchgesetzt.

## [1.15.10] - 2026-11-28
- **Streaming-Icons & Markendarstellung**: YouTube-Music- und YouTube-Symbole in der Anwendung sowie auf geteilten Webseiten auf die offiziellen zweifarbigen Vektorformen aktualisiert.
- **Server-Cache-Vorhaltedauer**: Gleitende Speicherdauer des serverseitigen Metadaten-Caches gemäß den API-Richtlinien der Streaming-Dienste von 90 auf 30 Tage angepasst.
- **Nutzungsbedingungen & Datenschutzhinweise**: Direkte Verweise und Links zu den Nutzungsbedingungen und Datenschutzerklärungen der unterstützten Streaming-Plattformen in allen 22 Web-Sprachen ergänzt.

## [1.15.9] - 2026-11-23
- **Erneutes Konvertieren importierter Playlists**: Bereits importierte Playlist-Dateien lassen sich nun direkt aus dem Verlauf für beliebige Ziel-Streamingdienste erneut konvertieren.
- **Erweiterte Playlist-Link-Erkennung**: Unterstützung für `/browse/VL...`- und `watch?list=`-Playlist-Adressen sowie korrigierte Suchabfragen beim Titel-Abgleich ergänzt.
- **Integritätsprüfung für die Musikerkennung (Beobachtungsmodus)**: Optionale Geräte-Integritätsprüfung für Token-Anfragen der Musikerkennung mit automatischem Fallback ergänzt, sodass eigenständige Builds und Offline-Umgebungen unberührt bleiben.
- **Stabilität von Upgrade-Dialog & Kauf-Telemetrie**: Zustand laufender Kauf-Dialoge bis zum Abschluss der Store-Transaktion stabilisiert, um Ereignis-Tracking und Rechte-Speicherung zuverlässig auszuführen.

## [1.15.8] - 2026-11-22
- **Sperrbildschirm-Schutz für Schnellzugriffs-Kachel**: Das Aufheben der Pausierung über die Schnellzugriffs-Kachel auf dem Sperrbildschirm fordert nun vor der Statusänderung zum Entsperren des Geräts auf.
- **Bereinigung beim Playlist-Export**: `.M3U8`-Exporte bereinigen Zeilenumbruch- und Steuerzeichen in Titel-Metadaten vollständig und prüfen Wiedergabe-Links vor dem Schreiben auf gültige `https://`-Adressen.
- **Zeitprüfung im lokalen Zwischenspeicher**: Lokale Status-Prüfungen im Offline-Zwischenspeicher gegen zurückgestellte Systemuhren und fehlende Ablaufzeitpunkte gehärtet.
- **Schnellere Playlist-Vorschau-Extraktion**: Beim Einlesen großer Quell-Playlists und Datei-Importe wird das Nachladen weiterer Seiten beendet, sobald das aktive Track-Limit erreicht ist, während die Gesamtzahl der Titel erhalten bleibt.

## [1.15.7] - 2026-11-21
- **Entkoppelte Open-Source-Builds**: Gehostete Cloud-Endpunkte aus der öffentlichen Quellcode-Konfiguration ausgelagert, sodass eigenständige Builds vollständig lokal und ohne externe Server-Abhängigkeiten laufen.
- **Marken- & Lizenzklarstellung**: Eigene Marken- und Asset-Richtlinie (`TRADEMARK.md`), einen GPLv3-Section-7(e)-Hinweis sowie aktualisierte Beitragsbedingungen ergänzt.
- **Dienst-Sicherheit & Zuverlässigkeit**: Serverseitige Zugriffsprüfungen bei der Link-Auflösung durch striktere Web-Client-Validierung und Ratenbegrenzung gehärtet sowie die Token-Endpunkt-Konfiguration bereinigt.

## [1.15.6] - 2026-11-20
- **Quellplattformen & Resolver-Updates**: Unterstützung für Last.fm-Track- und Album-Links als Quellplattform ergänzt sowie die Tidal-Katalogsuche auf den OpenAPI-v2-Flow migriert.
- **Musikerkennung & Telemetrie**: Temporäre Netzwerkfehler im Live-Scan sauber von echten Nicht-Treffern getrennt, Storefront-Timeouts gestrafft und ausstehende/abgebrochene Store-Fehler aus der Kaufabbruch-Telemetrie gefiltert.
- **Backend- & WebShare-Härtung**: Strikte URL-Schema-Prüfung auf geteilten Song- und Playlist-Seiten durchgesetzt, Zielplattformen sowie Feedback-E-Mails validiert, Podcast-Cache-Refreshes abgesichert und Coupon- sowie Token-Endpunkte gehärtet.
- **Koordinierte Upgrade-Hinweise**: Einmaligen, überspringbaren Upgrade-Hinweis nach den ersten erfolgreichen Konvertierungen sowie angepasste Meilensteine mit gegenseitiger Sperre zu Bewertungs-Abfragen ergänzt.

## [1.15.5] - 2026-11-19
- **Link-Sicherheit & Weiterleitungsprüfung**: Host- und Weiterleitungsprüfungen für geteilte Musik-, Podcast-, Hörbuch- und Share-Extension-Links verschärft, sodass ausschließlich verifizierte HTTPS-Streaming-Ziele geöffnet werden.
- **Abo-Status & Cache-Integrität**: Plattformübergreifende Freischaltungs-Auswertung im gemeinsamen Kern vereinheitlicht sowie serverseitige Prüfungen für Link-Auflösung, Playlist-Konvertierung und Cache-Endpunkte gehärtet.
- **Plattform-Zuverlässigkeit**: Mobile Flip-Orchestrierung und Metadaten-Extraktion gebündelt, um ein konsistentes Verhalten über Haupt-App, Share Extension und Kurzbefehle sicherzustellen.

## [1.15.4] - 2026-11-18
- **Schnellzugriff-Kacheln & Kurzbefehle**: Neue Schnellzugriffs-Kachel, App-Kurzbefehle und Deep-Links (`songflip://listen`, `songflip://clipboard`) für sofortiges Auflösen von Zwischenablage-Links und direkter Musikerkennung ergänzt.
- **Universal-Link im Schnellwähler**: Direktes Kopieren und Teilen von universellen `songflip.link`-Seiten direkt im Teilen-Menü, Schnellwähler und Zwischenablage-Banner integriert.
- **Zuverlässigkeit im Playlist-Converter**: Doppelte Konvertierungs-Anfragen und Doppel-Zählungen behoben, Track-Matching für Amazon Music und SoundCloud ergänzt sowie Speicherfehler bei 0-Treffer-Ergebnissen beseitigt.

## [1.15.3] - 2026-11-17
- **Suche & Einstieg**: Klickbare Beispiel-Tracks im leeren Such-Zustand sowie einen Wiederholen-Button bei fehlgeschlagener Katalogsuche ergänzt.
- **Link-Auflösung & Diagnose**: SoundCloud-Titelabgleich verschärft, um reine Künstler-Falschtreffer zu verhindern, Fehlerdiagnose bei fehlgeschlagenen Upgrades ergänzt und Bewertungs-Hinweise direkt nach erfolgreichen Treffern verfeinert.
- **Build, Doku & Store-Einträge**: Build-Pipeline-Aktionen, Architektur-Dokumentation, Sprachangaben und mehrsprachige Store-Texte aktualisiert.

## [1.15.2] - 2026-11-16
- **Sicherheit & Telemetrie-Hygiene**: Private Telemetrie-Fallbacks und Testdaten aus dem öffentlichen Quellcode entfernt, HTTPS-Prüfung für eigene Webhook-Endpunkte erzwungen und verbliebene CI-Workflow-Aktionen auf feste Commit-SHAs gepinnt.
- **Link-Auflösung & Audio-Stabilität**: Timeout-Erkennung und Coroutine-Abbruchbehandlung in den Resolvern korrigiert, rohe Audio-Fingerprinting-Puffer von Block-Verstärkungsänderungen entkoppelt und Signaturpuffer beim Mikrofon-Fallback sauber zurückgesetzt.
- **Speicher, Offline-Warteschlange & Nebenläufigkeit**: Redundante vollständige SQLite-Tabellenscans beim Lesen des Verlaufs beseitigt, Favoriten-Zählung sowie Offline-Scan-Warteschlange (max. 100 Einträge) synchronisiert und gemeinsame Zustände gegen parallele Zugriffe abgesichert.
- **Vollständige Mehrsprachigkeit**: Fehlende Übersetzungen für Dienst-Hinweise und Playlist-Standards in allen unterstützten Sprachen ergänzt, Traditionelles Chinesisch (`zh-Hant`/`zh-TW`) sowie Arabisch (`ar`) freigeschaltet und Datumsformate an die gewählte App-Sprache angepasst.

## [1.15.1] - 2026-11-15
- **Stabilität der Musikerkennung**: Fehleranfälligen Alt-Fallback bei der Trefferauflösung entfernt und Hintergrund-Snapshots abgesichert, sodass nicht erkannte Titel sauber den Hinweis ohne App-Absturz anzeigen.

## [1.15.0] - 2026-11-15
- **Search & Flip Feedback**: Taktiles Haptik-Feedback und eine kontrastreiche Status-Anzeige (inklusive Unterstützung für reduzierte Bewegung) während der Titel- und Link-Auflösung ergänzt.
- **Start- & Laufzeit-Performance**: Eigenes Baseline-Profile-Modul sowie einen automatisierten Generierungs-Workflow für schnellere Kaltstarts und flüssigere Darstellung eingerichtet.
- **Upgrade- & Fehler-Telemetrie**: Anonyme Erfassung abgeschlossener und fehlgeschlagener Upgrades vereinheitlicht sowie Sandbox-Transaktionen und Nutzerabbrüche herausgefiltert.
- **Akustische Erkennungsqualität**: Unveränderte Roh-Audiodaten für das akustische Fingerprinting beibehalten, während die visuelle Pegelanzeige reaktionsschnell bleibt.

## [1.14.20] - 2026-11-14
- **Text- & Übersetzungsformatierung**: Doppelte Prozentzeichen (`%%100` bzw. `100%%`) in Hinweistexten der Anleitung und Datenschutzerklärung in allen Sprachen korrigiert.
- **Release-Notes-Automatisierung**: Automatische Übernahme und Übersetzung der Versionshinweise aus dem Changelog verbessert.

## [1.14.19] - 2026-11-14
- **Direkte Streaming-Links**: Verbessertes direktes Öffnen von Qobuz-Titeln, damit gefundene Songs zuverlässig ohne Fehlerseiten starten.
- **Original-Alben & Regionale Treffer**: Die Titelsuche berücksichtigt nun die Geräteregion und bevorzugt Originalalben gegenüber "Best Of"-Zusammenstellungen.
- **Klarere Dienst-Hinweise**: Beim Teilen von Links noch nicht unterstützter Musikdienste erscheint ab sofort ein verständlicher Hinweis mit dem jeweiligen Dienstnamen.
- **Zuverlässige Diagnose**: Verbesserte Konfigurationsübergabe sorgt für eine durchgehend zuverlässige Erfassung anonymer Nutzungsstatistiken.

## [1.14.18] - 2026-11-13
- **Verlaufs- & Speicher-Wiederherstellung**: Lokaler Songverlauf wird wieder vollständig geladen, indem SQLite-Zeitlimit-Abfragen cursor-kompatibel ausgeführt und Schema-Aktualisierungen fehlertolerant abgesichert werden.
- **Manuelle Trefferauswahl**: Korrigierte Parameterübergabe bei der alternativen Trefferauflösung für nahtlose Aktualisierungen im Verlauf.
- **Build- & Test-Pipeline**: Optimierte automatisierte Testläufe sowie durchgängige SQLite-Bibliotheksverknüpfung für alle Binärziele.

## [1.14.17] - 2026-11-13
- **Link-Sicherheit & Weiterleitung**: Verbesserte Adressprüfung für Podcasts, Wiedergabelisten und eigene Endpunkte zur Vermeidung von Weiterleitungsschleifen.
- **Playlist-Verlauf & Zwischenspeicher**: Gespeicherte Wiedergabelisten öffnen jetzt zuverlässig im ursprünglich gewählten Ziel-Player ohne unnötiges Neuladen.
- **Datenbank-Stabilität**: Optimierte Datenbank-Zugriffe und bereinigte Verlaufs-Migration sorgen für schnelleres, konfliktfreies Speichern.
- **Schnellauswahl & Player-Erkennung**: Scrollbare Dienstauswahl auf kompakten Bildschirmen sowie erweiterte Erkennung alternativer und Podcast-Player.
- **Farbkontraste & Auswertung**: Statusanzeigen richten sich nun konsequent nach dem gewählten App-Design für bessere Lesbarkeit.

## [1.14.16] - 2026-11-13
- **Store-Katalog- & Konfigurations-Integrität**: Korrigierte Einbettung von Konfigurationsschlüsseln und Programmschemata in Release-Paketen für zuverlässige Katalog-Initialisierung.
- **Internationale Schrift- & Zeichenunterstützung**: Erhalt von Titel- und Künstlernamen nicht-lateinischer Schriften bei der Duplikatbereinigung und Suche.
- **Link- & Weiterleitungs-Sicherheit**: Strikte Adressprüfung auf allen Pfaden verhindert das Öffnen fehlerhafter oder nicht unterstützter Adressen.
- **Resolver-Präzision & Geschwindigkeit**: Gesteigerte Suchgenauigkeit in Musikkatalogen und Vermeidung unnötiger Downloads bei Kurz-Links.
- **Speicherkonsistenz & Stabilität**: Verbesserte Transaktions- und Verbindungseinstellungen für die lokale Datenbank schützen vor Konflikten.

## [1.14.15] - 2026-11-12
- **Internationale Schrift- & Zeichenunterstützung**: Erhalt von Titel- und Künstlernamen nicht-lateinischer Schriften bei der Duplikatbereinigung und Suche.
- **Link- & Weiterleitungs-Sicherheit**: Strikte Adressprüfung auf allen Pfaden verhindert das Öffnen fehlerhafter oder nicht unterstützter Adressen.
- **Resolver-Präzision & Geschwindigkeit**: Gesteigerte Suchgenauigkeit in Musikkatalogen und Vermeidung unnötiger Downloads bei Kurz-Links.
- **Speicherkonsistenz & Stabilität**: Verbesserte Transaktions- und Verbindungseinstellungen für die lokale Datenbank schützen vor Konflikten.
- **Audio-Umgebungserkennung**: Feinere Kalibrierung der Mikrofon-Erkennung zur realistischen Beurteilung von Umgebungsgeräuschen ohne Fehlalarme.
- **Erweiterte Sprachunterstützung**: Lückenlose Vervollständigung aller Sprachdateien inklusive vollständiger arabischer Übersetzung.

## [1.14.14] - 2026-11-11
- **Entkoppelte Architektur & Binär-Sicherheit**: Vollständige Trennung proprietärer Erkennungsbibliotheken aus der Versionsverwaltung für autarke Builds mit geschütztem automatisiertem Nachladen in Bereitstellungs-Pipelines (#168).
- **Konfigurations- & Telemetrie-Neutralität**: Konfigurationsvorlagen und Build-Standards verwenden neutrale Endpunkte ohne Offenlegung privater Infrastruktur.
- **Resiliente Katalog-Token-Auflösung**: Katalogsuch-Resolver beziehen Abfrage-Tokens dynamisch aus zentralen Registrierungsstellen statt über statische Fallbacks.
- **Bereinigung veralteter Schnittstellen**: Verschlankung von Verbindungs-, Haptik- und Banner-Routinen durch Entfernung überholter Alt-Prüfungen.
- **Strukturierte Speicher-Diagnostik**: Vereinheitlichung interner Persistenz-Protokollierung über alle Plattformen zur präzisen Fehleranalyse.
- **Beitrags-Standards & Abhängigkeits-Audits**: Einführung automatisierter Sicherheitsprüfungen für Bibliotheken und strukturierter Richtlinien für Beiträge.

## [1.14.13] - 2026-11-10
- **Anghami-Link-Registrierung**: Vollständiges Abfangen von Anghami-Links im System sowie Integration in die Standard-App-Auswahl (#203).
- **Robuste Link-Auflösung & Wiederholungslogik**: Fehlgeschlagene Shortlink-Auflösungen blockieren den Speicher nicht mehr, sodass Wiederholungsversuche nach Verbindungsproblemen sofort greifen (#D8).
- **Präzise Titel-Erkennung**: Strikte Parameter-Trennung bei der Identifikation von Einzeltiteln aus Album- und Web-Links (#L11).
- **Datenschutz & Cloud-Ausschluss**: Schutz temporärer Sitzungsdaten vor unbefugtem Cloud- und Geräte-Transfer (#A10).

## [1.14.12] - 2026-11-10
- **Anghami-Streaming-Integration**: Vollständige Unterstützung für Anghami als Quell- und Ziel-Player beim Konvertieren und Weiterleiten von Titeln (#203).
- **Wiedergabelisten-Bereinigung & Rauschfilter**: Automatische Erkennung und Filterung synthetischer Ghost-Tracks und Hintergrundgeräusche vor der Konvertierung (#211).

## [1.14.11] - 2026-11-10
- **Akustik-Scan Signal-Führung**: Echtzeit-Hinweise zur Audioqualität (zu leise, optimal, übersteuert/zu laut) mit lokalisierter Benutzerführung in 31 Sprachen (#216).
- **Modulare Komponenten-Architektur**: Aufteilung monolithischer Sheets in modulare Einzelkarten und Teilbereiche für bessere Wartbarkeit und schnellere UI-Laufzeit (#241).
- **Datenwiederherstellung & Speichersicherheit**: Zuverlässiger Zugriff auf gespeicherte Titel im Verlauf wiederhergestellt und Konflikte bei der Datenbankinitialisierung behoben (#232).
- **Verlaufserhaltung & Ausfallsicherheit**: Lokale Titelchroniken und Favoriten bleiben bei allen Aktualisierungen dauerhaft und unterbrechungsfrei erhalten.

## [1.14.10] - 2026-11-10
- **Grammatikalische Pluralregeln & Feinschliff**: Native Plural-Variationen für alle unterstützten Sprachen für präzise Zähler und Statusanzeigen ohne unschöne Klammerzusätze.
- **Endpunkt-Sicherheit & Ratenbegrenzung**: Erweiterte Absicherung der Erkennungs- und Cache-Endpunkte durch strikte Client-Prüfungen und adaptive Ratenbegrenzung.

## [1.14.9] - 2026-11-10
- **Datenintegrität & Speicherzuverlässigkeit**: Aktivierung lückenloser Datenbankschema-Prüfungen zur dauerhaften Absicherung lokaler Verlaufsdaten.
- **Fehlertransparenz**: Beseitigung stiller Fehlerpfade bei der Weiterleitung für verlässliche Rückmeldungen bei Netzwerkunterbrechungen.
- **Lokalisierung & Feinschliff**: Vervollständigung mehrsprachiger Systemhinweise für 12 weitere Sprachen und Optimierung traditioneller Schriftzeichen.
- **Sicherheit der Build-Pipeline**: Härtung automatisierter Build-Abläufe durch kryptografisch fixierte Signaturen und fortlaufende Abhängigkeitsprüfung.

## [1.14.8] - 2026-11-10
- **Datenschutz & Privatsphäre**: Die Erkennung von Links in der Zwischenablage löst keine unaufgeforderten Netzwerkanfragen im Hintergrund mehr aus.
- **Leistung & Ressourcenschutz**: Der Import von Wiedergabelisten erfolgt nun vollständig asynchron mit einer 2MB-Dateigrößenbegrenzung zum Schutz vor Blockaden.
- **Architektur & Routing**: Vereinheitlichung der Weiterleitungs- und Fehlerlogik über eine zentrale Abstimmung für verlässliches Verhalten beim Öffnen von Titeln.
- **Zustandsverwaltung**: Bereinigung und Beschleunigung der internen Zustandsprüfung für Offline-Zwischenspeicher.

## [1.14.7] - 2026-11-10
- **Datenschutz & Privatsphäre**: Vollständige Datenschutzerklärungen integriert und externe Netzwerkanfragen durch rein lokale Code-Erstellung auf dem Gerät eliminiert.
- **Cache-Zuverlässigkeit**: Optimierte Gültigkeitsdauer für temporäre Suchausweichrouten mit automatischer Erneuerung bei fortlaufendem Verlaufsschutz.
- **Systemstabilität**: Robuste Weiterleitung bei Konfigurationswechseln und Absicherung paralleler Hintergrundabläufe bei der Listenkonvertierung.

## [1.14.6] - 2026-11-10
- **Sicherheit & Verknüpfungs-Routing**: Härtung dynamischer Kurzbefehle zur ausschließlichen Auflösung aus dem lokalen Verlauf mit strikter Schema-Prüfung.
- **Link-Normalisierung**: Korrigierte Pfadverarbeitung für Wiedergabelisten und Sets zur zuverlässigen Formaterkennung.
- **Datensicherheit & Migration**: Schutzprüfungen für die Übertragung historischer Einträge zur Verhinderung von Datenverlust.
- **Dienst-Zuverlässigkeit**: Verbesserte Ausweichrouten bei Server-Verzögerungen und optimierte Hintergrundinitialisierung.

## [1.14.5] - 2026-11-10
- **Status-Anzeige & Store-Metadaten**: Kompakte Status-Ansicht für aktive Mitgliedschaften harmonisiert sowie sprachneutrale Release-Texte synchronisiert.

## [1.14.4] - 2026-11-09
- **Native Angebots-Ansicht**: Umstellung auf native, dynamisch verwaltete Angebots-Layouts mit verbesserter Schließen-Steuerung und 26 Sprachen.

## [1.14.3] - 2026-11-09
- **Zuverlässige Player-Erkennung & Weiterleitung**: Präzisierte automatische Player-Erkennung verhindert die fälschliche Vorauswahl nicht installierter Musikdienste und garantiert zuverlässigen Web-Fallback im Browser.
- **Systemstabilität**: Optimierte Verknüpfungs- und Weiterleitungslogik zur Vermeidung stiller Abbrüche beim Öffnen von Titeln.

## [1.14.2] - 2026-11-09
- **Stabilität & Zuverlässigkeit**: Optimierte interne Verarbeitungsabläufe und Speicherverwaltung für schnellere und zuverlässigere Weiterleitungen.
- **Barrierefreiheit & Kontraste**: Verbesserte Farbkontraste und optimierte Bedienungshilfen bei Schaltflächen und Bedienelementen.
- **Dokumentation**: Aktualisierte Richtlinien und Anleitungen.

## [1.14.1] - 2026-11-09
- **Cache-Datenintegrität**: Schreibgeschützte Deduplizierung im Link-Cache stellt sicher, dass Verlaufseinträge beim Abrufen der Liste niemals dauerhaft aus dem Speicher gelöscht werden.
- **Lokalisierung der Systemintegration**: Vollständige mehrsprachige Lokalisierungsressourcen für die Teilen-Erweiterung eingebunden, um unübersetzte Platzhaltertexte zu verhindern.
- **Robuster Datei-Import**: Unterstützung für mehrere Zeichenkodierungen (UTF-8, UTF-16, Latin-1, Windows-1252) und fehlerresistente Rückmeldungen beim Importieren von Playlist-Dateien.
- **Status-Validierung & Verifizierung**: Kryptografische HMAC-Verifizierung für zwischengespeicherte erweiterte Funktionsstatus und Lizenz-Token hinzugefügt.
- **Fehlerbehandlung & Zuverlässigkeit**: Vollständige Fehlerprotokollierung und verständliche Nutzerhinweise für System-Teilendialoge und Netzwerk-Timeouts ergänzt.

## [1.14.0] - 2026-11-09
- **Sicherheits- & Weiterleitungs-Härtung**: Standardisiertes URL-Parsing über Ktor mit strikter Abweisung von Userinfo-Bestandteilen (`@`) gegen Phishing und Host-Spoofing. Verschärftes Subdomain-Matching mit TLD-Validierung.
- **Repository-Architektur & Closed-Source-Entkopplung**: Vollständige Entkopplung der Backend-Dienste aus der Submodul-Struktur für reibungsloses, autarkes Klonen und Bauen des Open-Source-Clients.
- **Rechtssicherheit & Lizenz-Ergänzung (GPLv3 §7)**: Formelle Zusatzerlaubnis nach Abschnitt 7 zum Verlinken proprietärer Bibliotheken (ShazamKit, RevenueCat) und für den Store-Vertrieb.
- **CI- & Secrets-Hygiene**: Beschränkung sensibler App Store Connect Secrets rein auf Upload-Schritte sowie Bereinigung getrackter Fallback-Keys.

## [1.13.7] - 2026-11-09
- **Differenzierte Playlist-Führung & Export-Hinweise**: Eindeutige Wiedergabe- und M3U8/CSV-Export-Hinweise für Streaming-Dienste ohne externe Queue-Deeplinks (Qobuz, Tidal, Apple Music, Deezer).
- **Einheitliche Suche & Link-Eingabe**: Automatische Musiklink-Erkennung mit 1-Klick-Wiedergabe und Einfügen-Aktion direkt im Suchfeld.
- **Kompakter Schnellstart-Leitfaden**: Neuer interaktiver Leitfaden für Teilen, Suchen/Einfügen und 0-Klick-Weiterleitung – jederzeit in den Einstellungen aufrufbar.

## [1.13.6] - 2026-11-06
- **App Store Review Richtlinien-Konformität & Resilienz**: Promo-Code-Eingabefeld zur Einhaltung der Apple-Richtlinien vollständig entfernt (Guideline 3.1.1). Initialisierung der StoreKit-Angebote mit automatischem Retry und klaren Statusanzeigen gehärtet (Guideline 2.1(b)).

## [1.13.5] - 2026-11-06
- **Nahtlose Menü-Navigation**: Beim Schließen der Link-Einrichtung kehrt die App direkt in die Einstellungen zurück.
- **Flackerfreie Weiterleitung**: Keine visuellen Übergangseffekte bei schneller Link-Umwandlung.
- **Saubere Titel & Versions-Schutz**: Intelligente Bereinigung sichert Originalaufnahmen und verhindert unerwünschte Remixes.
- **Konflikt-Erkennung**: Geführte Behebung bei kollidierenden Standard-Apps von Drittanbietern.

## [1.13.4] - 2026-11-05
- **Erweiterte Unterstützung für Audiophile & Alternative Player**: Nahtlose Ansteuerung spezialisierter Hi-Res-Player, Netzwerk-Streamer und Open-Source-Clients.
- **Autarke Notfall-Scraper**: Hochgradig widerstandsfähige Direkt-Auflösung von Musik-Embeds und Medien-Streams für unterbrechungsfreie Weiterleitungen selbst bei Netzwerk- oder Serverstörungen.
- **Erweiterte Podcast-Weiterleitung**: Ausbau der Erkennung und Übergabe an spezialisierte Podcast-Player und Feed-Reader.
- **Optimierte Performance & Wiedergabezuverlässigkeit**: Verbesserter Player-Start, harmonisierte Ausweichrouten und beschleunigte Metadaten-Erkennung über Streaming-Kataloge hinweg.

## [1.13.3] - 2026-11-04
- **Kontextsensitive Video- und Titelbereinigung**: Intelligente Bereinigung von Video-Zusätzen (wie offizielle Musikvideos, Visualizer oder Songtext-Hinweise) bei verlässlichem Erhalt echter Remixe und Live-Aufnahmen.
- **Versions- und Remix-Schutz**: Fortschrittliche Kandidaten-Bewertung schützt Originalaufnahmen vor ungewollten Remixen, Club-Mixes oder alternativen Bearbeitungen.
- **Flackerfreie Weiterleitung**: Ruhiger Übergang bei sofortigen Link-Auflösungen mit dezenter Ladeanzeige erst bei spürbarer Netzwerkverzögerung.
- **Harmonisierte Menü-Navigation & Link-Diagnose**: Nahtloses Zurücknavigieren in den Einstellungen, einheitliche Farbgebung und erweiterte Konflikterkennung für alle 10 Streaming-Dienste.

## [1.13.2] - 2026-11-03
- **Audiomack- & Idagio-Integration**: Volle Unterstützung für Audiomack und Idagio als Quell- und Zieldienst mit direktem Abspielen und Web-Player-Fallback.
- **Harmonisierte Ziel-Player-Auswahl**: Vereinheitlichung auf 10 direkte Streaming-Zieldienste über alle Plattformen hinweg.
- **Erweiterte Plattform-Harmonisierung**: Ausbau der Link-Erkennung und flüssige Weiterleitung über alle Musikdienste hinweg.

## [1.13.1] - 2026-11-03
- **Audiomack- & Idagio-Integration**: Volle Unterstützung für Audiomack und Idagio als Quell- und Zieldienst mit direktem Abspielen und Web-Player-Fallback.
- **Ziel-Player-Parität**: Vollständige Ziel-Dienst-Auswahl für Audiomack, Idagio, Bandcamp und Beatport auf allen Plattformen.
- **Erweiterte Plattform-Harmonisierung**: Ausbau der Link-Erkennung und flüssige Weiterleitung über alle 12 Musikdienste hinweg.

## [1.13.0] - 2026-11-03
- **Audiomack-Integration**: Volle Unterstützung für Audiomack als Quell- und Zieldienst mit direktem Abspielen von Titeln, Album-Links und Web-Player-Fallback.
- **Idagio-Integration**: Umfassende Klassik-Unterstützung mit Idagio als Quell- und Zieldienst samt präziser Werkauflösung und direkter Suchweiterleitung.
- **Erweiterte Plattform-Harmonisierung**: Ausbau der plattformübergreifenden Link-Erkennung und flüssige Weiterleitung über alle Musikdienste hinweg.

## [1.12.6] - 2026-11-02
- **Harmonisierte Setup-Hinweise**: Einladende, klare Statusanzeige und abgestimmte visuelle Hierarchie für Standard-Musiklinks.
- **Verbesserte Cache-Sicherheit & Validierung**: Strengere Verifizierungsanforderungen über mehrere Plattformen hinweg stellen sicher, dass nur geprüfte Direkteinträge im globalen Zwischenspeicher landen.
- **Ausfallsicherheit & Abfrageschutz**: Intelligente Schutzschalter und strukturierte Behandlung von Ratenbegrenzungen bei externen Musikkatalogen verhindern übermäßige Netzwerkanfragen.

## [1.12.5] - 2026-11-01
- **Präzisere Titelerkennung & Diakritika-Normalisierung**: Akzente, Sonderzeichen und stilisierte Schreibweisen werden für exaktere Übereinstimmungen bei der Musikkatalogsuche harmonisiert.
- **Erweiterte Playlist-Konvertierung für Qobuz**: Vollständige Titelzuordnung und direkte Wiedergabelistenübertragung für Qobuz inklusive lokaler Dateiexporte.
- **Direkte Titel-Suche bei Weiterleitungen**: Suchweiterleitungen zu Qobuz führen nun unmittelbar zum Titel-Reiter im Webkatalog statt zur Albumübersicht.
- **Leistungsoptimierung & Reaktionszeiten**: Lokales Zwischenspeichern von Kurzlinkauflösungen und globales Zeitlimit zur Vermeidung von Wartezeiten.

## [1.12.4] - 2026-11-01
- **Präzisere Direkterkennung**: Verfeinerte Link-Auflösung für Musiktitel und Alben für noch schnellere Direktweiterleitungen.
- **Optimierte Statusanzeige**: Zuverlässige und konsistente Kontingentdarstellung bei der Erkennung laufender Songs.
- **Stabilität & Zuverlässigkeit**: Verfeinerte Hintergrundauflösung und verbesserte Fehlerbehandlung für nahtlose Konvertierungen.

## [1.12.3] - 2026-10-31
- **Haptisches Feedback bei Musikerkennung**: Subtile spürbare Bestätigung im Moment der Song-Erkennung, während die Weiterleitung zum Ziel-Player nahtlos fortgeführt wird.
- **Nahtlose Web-Fallback-Navigation**: Zuverlässiges Öffnen im integrierten Browser-Tab, falls Ziel-Musik-Apps nicht installiert sind, wodurch Schleifen verhindert werden.
- **Resistente Playlist-Konvertierung**: Permanente Fehler werden klar erkannt und erneute Versuche durch Klick-Cooldowns gegen wiederholte Fehlversuche geschützt.
- **Erweitertes Matching für Tidal & Deezer**: Mehrstufige Erkennung von Titeln mit Subtiteln und Gastkünstlern mit höherem Treffer-Limit auf Augenhöhe mit Qobuz.
- **Vollständige Übersetzungen für Datei-Import**: Lokalisierung aller Playlist-Datei-Import-Texte in sämtlichen unterstützten Sprachen.

## [1.12.2] - 2026-10-30
- **Erkennung von Künstler-Kollaborationen**: Erweiterte Erkennung über Musikkataloge hinweg mit Unterstützung für gemeinsame Veröffentlichungen und Gastkünstler.
- **Präzisere Titelerkennung im Streaming-Katalog**: Mehrstufige Auflösung für Songs mit Versions- und Untertitel-Zusätzen für eine deutlich höhere Trefferquote.
- **Zuverlässige Weiterleitung bei Katalog-Suchen**: Optimierte Suchweiterleitung für Qobuz, sodass Suchen verlässlich mit vollständigen Ergebnissen im Web-Katalog geladen werden.
- **Stabilität & Systemoptimierungen**: Bereinigte Systemkomponenten beim Datei-Import sowie optimierte Hintergrunddiagnose für maximale Zuverlässigkeit.

## [1.12.1] - 2026-10-30
- **Präzisere Titelerkennung im Streaming-Katalog**: Mehrstufige Auflösung für Songs mit Versions- und Untertitel-Zusätzen für eine deutlich höhere Trefferquote bei Direktverlinkungen.
- **Zuverlässige Weiterleitung bei Katalog-Suchen**: Optimierte Suchweiterleitung für Qobuz, sodass Suchen verlässlich mit vollständigen Ergebnissen im Web-Katalog geladen werden.
- **Stabilität & Systemoptimierungen**: Bereinigte Systemmeldungen und optimierte Diagnoseverarbeitung im Hintergrund für maximale Zuverlässigkeit.

## [1.12.0] - 2026-10-30
- **Universeller Datei-Import für Playlisten**: Import lokaler Musiklisten aus `.m3u8`-, `.csv`- und einfachen Textdateien zur direkten Konvertierung in Streaming-Wiedergabelisten.
- **Architektonische Bereinigung & schnellere Ladezeiten**: Konsolidierte Lokalisierungsstrukturen in native Ressourcenkataloge und modularisierte Benutzeroberflächen-Komponenten für erhöhte Stabilität.

## [1.11.11] - 2026-10-30
- **Verbesserte Fehlerbehandlung**: Präzisere Fehlererkennung und optimierte Verarbeitung bei Playlist-Konvertierungen für mehr Stabilität.
- **Architektonische Konsolidierung**: Vereinheitlichung zentraler Grenzwerte im gemeinsamen Datenkern sowie Harmonisierung der Künstler-Namensnormalisierung über alle Streaming-Kataloge.

## [1.11.10] - 2026-10-29
- **L2-Cache Selbstheilung & Datenintegrität**: Der High-Speed Edge-Cache verwirft und repariert unvollständige Einträge ohne Titel- oder Künstler-Metadaten automatisch per Live-Resolve.
- **Slug-unabhängige Apple-Music-Auflösung**: Apple-Music-Track- und Album-IDs werden über variierende URL-Text-Slugs hinweg deterministisch im Cache zugeordnet.
- **Harmonisierung der Song-Editionen**: Beispiel-Tracks und Vorlagen wurden plattformübergreifend auf die offiziellen Album-Versionen abgeglichen.

## [1.11.9] - 2026-10-29
- **Verbesserte Musikerkennung**: Schnellere und zuverlässigere akustische Erkennung mit nativer Systemintegration und direkter Offline-Synchronisierung.
- **Erhöhte Sicherheit & Stabilität**: Gehärtete URL-Prüfungen für Cache-Abfragen sowie optimierte Ressourcen- und Speicherverwaltung im Hintergrund.
- **Leistungs- & Cache-Optimierung**: Schnellere Verlaufserkennung ohne Verzögerungen und abgesicherte Datenmigration.
- **Build-Architektur**: Entkoppelte externe Abhängigkeiten mit Dual-Mode-Konfiguration und standardisierten Build-Skripten.

## [1.11.8] - 2026-10-29
- **Suchweiterleitung für Streaming-Dienste**: Fehlerfreie Weiterleitung bei der Titelsuche für Qobuz, sodass Suchen direkt und zuverlässig im Ziel-Player geladen werden.
- **Verlaufs- & Favoritenerhalt**: Aktualisierungen im Hintergrund zwischengespeicherter Titel überschreiben weder Favoritenmarkierungen noch gespeicherte Verläufe.
- **Systemstabilität & Sicherheit**: Gehärtete kryptografische Code-Prüfung, verbesserte Zeitlimits bei der Playlist-Verarbeitung und optimierte Wiederaufnahme der Audioaufnahme nach Unterbrechungen.
- **Vollständige Übersetzungen**: Ergänzung fehlender Übersetzungen für Playlist-Meldungen und Systemdialoge in allen unterstützten Sprachen.

## [1.11.7] - 2026-10-28
- **Vollständige Benutzeroberflächen-Lokalisierung**: Bereinigung verbliebener englischsprachiger Texte bei Playlist-Hinweisen und Barrierefreiheits-Schaltflächen in allen 34 Sprachen.
- **Zentrale Versionsverwaltung & Netzwerk-Hygiene**: Dynamische Aktualisierung von Versionsangaben bei Dienstanfragen über eine zentrale Konfiguration sowie strukturierte Diagnosemeldungen im Datenkern.
- **Konsistente Status- und Zeitlimit-Rückmeldungen**: Vereinheitlichte englischsprachige Systemmeldungen bei Überschreitung von Zeitlimits während der Link-Konvertierung.

## [1.11.6] - 2026-10-27
- **Präzisere Studio-Titel-Erkennung**: Musiksuche und Link-Konvertierung bevorzugen jetzt verlässlich originale Studio-Versionen gegenüber Remixen, Live-Aufnahmen und Akustik-Fassungen.
- **Zuverlässigere Musikerkennung**: Akustische Erkennung mit weltweitem Katalog-Rückgriff für internationale Veröffentlichungen und dezentem Pegel-Hinweis.
- **Flüssigerer Verlauf & Cover-Aktualisierung**: Optimierte Nachladung von Album-Covern im Verlauf reduziert Datenübertragungen und beschleunigt die Anzeige.
- **Bequeme Gutschein-Aktivierung & Detailpflege**: Direktes visuelles Feedback bei Gutscheincodes über der Tastatur, vollständige Übersetzungen und interne Stabilitätssteigerungen.

## [1.11.5] - 2026-10-26
- **Verbesserte regionale Katalogsuche**: Titelsuchen berücksichtigen nun dynamisch die jeweilige Systemregion, was die Treffergenauigkeit bei regionalen Veröffentlichungen und internationalen Titeln spürbar erhöht.
- **Sicherheitsaktualisierung**: Zugriffsberechtigungen für interne Hintergrunddienste wurden gehärtet, um die Systemsicherheit weiter zu stärken.
- **Dokumentation & Konfigurationsvorlagen**: Aktualisierte Repository-Dokumentation, standardisierte Konfigurationsvorlagen und erweiterte Sicherheitsrichtlinien.

## [1.11.4] - 2026-10-24
- **Schnellere Player-Auswahl**: Das Ziel kann jetzt direkt im Erkennungs- und Trefferbildschirm gewechselt werden.
- **Playlists aus dem Verlauf neu konvertieren**: Gespeicherte Playlists können direkt aus dem Verlaufsmenü an einen neuen Zielplayer angepasst werden.
- **Präzises Teilen mehrteiliger Playlists**: Beim Teilen großer, aufgeteilter Playlists wird exakt der aktuell ausgewählte Teil weitergegeben.
- **Erweiterte Player-Unterstützung & Feinschliff**: Verbesserte Unterstützung für alternative Musik-Player bei der Titelsuche sowie optimierte Menüs und klarere Status-Hinweise.

## [1.11.3] - 2026-10-23
- **Zuverlässigere Musikerkennung**: Höhere Treffergenauigkeit bei der akustischen Titelerkennung durch weltweiten Katalog-Fallback, auch für internationale Titel und Spezialveröffentlichungen.
- **Präzisere Hinweise für Playlists**: Klare und frühzeitige Hinweise für private oder personalisierte Playlists direkt bei der Erkennung und Weiterleitung.

## [1.11.2] - 2026-10-22
- **Verbesserte Link-Weiterleitung**: Höhere Zuverlässigkeit beim direkten Teilen von Links aus Musik-Apps mit optimierter Weiterleitungs-Erkennung und direktem Wiedergabestart.
- **Allgemeine Stabilität & Performance**: Verfeinerte Link-Bereinigung und verbesserte Fehlerbehandlung für einen reibungslosen Ablauf im Hintergrund.

## [1.11.1] - 2026-10-21
- **Verfeinerter Song-Verlauf & Dubletten-Bereinigung**: Zuverlässigere Verlaufssynchronisation und automatische Bereinigung doppelter Einträge, wobei Favoriten und Zeitstempel exakt erhalten bleiben.
- **Verbesserte Link-Auflösung & Zeitlimits**: Erweiterte URL-Normalisierung für internationale Schriftzeichen, optimierte Link-Bereinigung und verbesserte Behandlung von Netzwerk-Zeitlimits.
- **Übersichtlichere Playlists & Barrierefreiheit**: Klare Hinweise bei Streaming-Diensten ohne direkte Playlist-Import-Funktion, vergrößerte Touch-Bedienflächen und optimierte Kontraste für bessere Lesbarkeit.

## [1.11.0] - 2026-10-21
- **Zuverlässigere Offline-Musikerkennung**: Ohne Verbindung aufgenommene Erkennungen bleiben bei kurzzeitigen Netzwerkschwankungen sicher erhalten und werden bei stabiler Verbindung automatisch aufgelöst.
- **Sicherheits- & Sprach-Aktualisierung**: Modernisierte kryptografische Code-Prüfung bei nahtloser Funktions-Beibehaltung, alle 34 Sprachkataloge synchronisiert und Suche bei Sonderzeichen verfeinert.

## [1.10.5] - 2026-10-21
- **Umfassendere Katalogsuche ohne Dubletten**: Die integrierte Suche zeigt jetzt deutlich mehr eindeutige Titel bei Künstler- und Song-Suchanfragen an und filtert doppelte Treffer aus Compilations, Best-Of-Alben und Remaster-Ausgaben automatisch zugunsten der originalen Studio-Veröffentlichung heraus.
- **Erweiterte Player-Erkennung & Auswahl**: Verbesserte automatische Erkennung kompatibler Musik-Player und erweiterte Auswahl des bevorzugten Players über alle unterstützten Streaming-Dienste hinweg.

## [1.10.4] - 2026-10-20
- **Zuverlässige Gutschein-Einlösung & Darstellungs-Verbesserungen**: Einen Fehler bei der kryptografischen Signaturprüfung behoben, durch den bestimmte Gutscheincodes abgelehnt wurden, sowie die Funktionsübersicht mit feststehendem Kopfbereich und automatischem Scrollen beim Eingeben eines Codes optimiert.
- **Präziserer Abgleich für Alben & Deluxe-Editionen**: Verbesserte Treffergenauigkeit für Deluxe- und Bonus-Track-Alben bei Apple Music, Deezer, Tidal, Qobuz und YouTube Music sowie zuverlässigere Direkt-Weiterleitung für YouTube-Music-Alben.

## [1.10.3] - 2026-10-20
- **Schnellzugriff für Listen & Flip**: Starte die Musikerkennung jetzt direkt über die Schnellzugriffs-Kachel im Systemmenü, durch langes Drücken auf das App-Symbol auf dem Startbildschirm oder per System-Kurzbefehl – ganz ohne vorheriges Öffnen der Haupt-App.
- **Allgemeine Stabilität**: Kleinere Verbesserungen an der Oberfläche und der internen Zuverlässigkeit.

## [1.10.2] - 2026-10-20
- **Verbesserte Wiedergabe-Weiterleitung**: Optimierte direkte Link-Übergabe und zuverlässigeres Fallback-Verhalten für Titel, Alben, Künstler und Playlists bei Tidal und YouTube Music.
- **Allgemeine Stabilität**: Kleinere Verbesserungen an der Oberfläche und der internen Zuverlässigkeit.

## [1.10.1] - 2026-10-20
- **Zuverlässige Gutschein-Erkennung**: Einen Fehler behoben, durch den in früheren Versionen eingelöste Gutscheincodes nach einem Update inaktiv werden konnten, sowie die erneute Aktivierung auf demselben Gerät verbessert.

## [1.10.0] - 2026-10-20
- **Audiophile Qualitäts-Priorisierung**: Neue Option in den Einstellungen, die bei der Song-Auflösung auf Tidal, Qobuz, Apple Music und Deezer gezielt 24-Bit Hi-Res-, Lossless-, Dolby-Atmos- und originale Studio-Album-Versionen gegenüber Radio-Edits, Compilations und Cover-Versionen bevorzugt.
- **Vollständige Übersetzungen & Stabilität**: Beschreibungen in allen 34 unterstützten Sprachen ergänzt und die direkte Katalogsuche auf Tidal weiter verbessert.

## [1.9.11] - 2026-10-20
- **Schnellere Weiterleitung bei fremden Video- & Web-Links**: Geteilte Links von nicht unterstützten Video- oder Web-Plattformen werden jetzt ohne Wartezeit direkt geöffnet und zeigen einen hilfreichen Hinweis auf Listen & Flip zur Musikerkennung in Videos.
- **Vollständige Übersetzungen & Feinschliff**: Neue Hinweise in allen 34 unterstützten Sprachen ergänzt sowie interne Diagnose- und Stabilitätsverbesserungen.

## [1.9.10] - 2026-10-19
- **Zuverlässigere Playlist-Umwandlung & Verlaufs-Aktualisierung**: Das erneute Auflösen gespeicherter Playlists im Verlauf führt jetzt einen vollständigen Neuabgleich der Titel durch und aktualisiert den Eintrag direkt vor Ort. Zudem wurde die Synchronisation beim direkten Teilen von Playlists aus anderen Apps verbessert.
- **Klareres Playlist-Banner & präzise Titelanzahl**: Kopierte Playlists auf dem Startbildschirm zeigen jetzt direkt den gewählten Ziel-Player auf der Aktionsschaltfläche an, und umgewandelte Playlists weisen die gesamte ursprüngliche Titelanzahl aus.

## [1.9.9] - 2026-10-19
- **Fairere Erkennungs-Zählung & sauberer Verlauf**: Wird ein bereits im Verlauf gespeicherter Song erneut über Listen & Flip erkannt, wird der bestehende Eintrag aktualisiert, ohne eine weitere freie Erkennung abzuziehen oder doppelte Einträge anzulegen.
- **Optischer Feinschliff**: Einheitliches Wellenform-Symbol für erkannte Songs im Verlauf sowie optimierte Darstellung langer Schaltflächentexte auf der Ergebniskarte.

## [1.9.8] - 2026-10-19
- **Verbesserte Musikerkennung & Pegelanpassung**: Optimierte Mikrofon-Signalverstärkung und dynamische Lautstärke-Hinweise, damit Musik in deiner Umgebung auch bei leiserer Wiedergabe zuverlässig über Listen & Flip erkannt wird.
- **Übersichtlichere Funktionsübersicht**: Aufgeräumte Darstellung der Funktionsübersicht sowie verfeinerte Übersetzungen in allen unterstützten Sprachen.

## [1.9.7] - 2026-10-19
- **Zuverlässigere Musikerkennung**: Verbesserte Stabilität der Audioaufnahme und optimierte Raumklang-Empfindlichkeit für eine schnellere und treffsichere Song-Erkennung bei Listen & Flip.
- **Allgemeine Stabilität**: Interne Synchronisations- und Leistungsverbesserungen.

## [1.9.6] - 2026-10-19
- **Klareres Offline-Feedback bei der Musikerkennung**: Verbesserte Status-Hinweise beim Starten der Musikerkennung ohne aktive Internetverbindung sowie vervollständigte Übersetzungen in allen 34 unterstützten Sprachen.

## [1.9.5] - 2026-10-19
- **Listen & Flip (Musikerkennung)**: Erkenne Musik in deiner Umgebung direkt in SongFlip. Erkannte Songs werden sofort für deinen bevorzugten Musik-Player aufgelöst und im Verlauf gespeichert – ganz ohne störendes Auto-Play.
- **Offline-Club-Modus**: Kein Empfang im Club oder in der Bar? Speichere den Audio-Fingerabdruck offline und lasse den Song automatisch erkennen, sobald du wieder online bist.
- **Filter für erkannte Songs**: Finde alle unterwegs erkannten Titel jederzeit über das neue „Erkannt"-Badge und den passenden Filter im Song-Verlauf wieder.

## [1.9.4] - 2026-10-19
- **Klarere Statusanzeige im Kopfbereich**: Dezentere und übersichtlichere Darstellung des Status-Badges im Startbildschirm, damit aktive Funktionen auf einen Blick klar unterscheidbar sind.
- **Schnellere Erkennung für SoundCloud & Bandcamp**: Direktere Auflösung geteilter SoundCloud- und Bandcamp-Links für einen noch schnelleren Wiedergabestart.
- **Verbesserter Playlist-Zwischenspeicher**: Zuverlässigere Speicherung bereits umgewandelter Titel über alle unterstützten Musikdienste hinweg.

## [1.9.3] - 2026-10-18
- **Bessere Erkennung für Qobuz, Beatport & Musikerkennung**: Kopierte und geteilte Links von Qobuz, Beatport und Musikerkennungsdiensten werden beim Öffnen der App und im Teilen-Menü jetzt sofort erkannt.
- **Präzisere Song-Auswahl & Suche**: Die manuelle Auswahl alternativer Song-Versionen sowie das Teilen universeller Links aus der Suche funktionieren jetzt zuverlässig für alle Musikdienste.
- **Verlässlicher Verlauf & Favoriten**: Dein Song-Verlauf und deine Favoriten bleiben bei Updates sowie beim Aktualisieren einzelner Links dauerhaft erhalten.
- **Vollständige Übersetzungen & Feinschliff**: Fehlende Texte in allen unterstützten Sprachen wurden ergänzt und das Umschalten des Erscheinungsbilds verbessert.

## [1.9.2] - 2026-10-16
- **Manuelle Treffer-Korrektur im Verlauf**: Korrigiere die Song-Zuordnung jetzt direkt über das Drei-Punkte-Menü im Verlauf, falls du eine bestimmte Version oder einen anderen Remix auswählen möchtest.
- **Schnellzugriff im Kopfbereich**: Öffne deine Status- und Funktionsübersicht direkt per Fingertipp auf das Badge oben auf dem Startbildschirm.
- **Übersetzungen & Stabilität**: Absturz beim Öffnen von Untermenüs in bestimmten Spracheinstellungen behoben sowie Formatierungen in allen unterstützten Sprachen korrigiert.

## [1.9.1] - 2026-10-15
- **Neue Musikdienste**: Volle Unterstützung für Musik-Links von Qobuz und Beatport – entdecke und teile Songs aus noch mehr Quellen.
- **Qobuz als Ziel-Player**: Wähle Qobuz als bevorzugten Musik-Player aus, um weitergeleitete Songs direkt in bester Klangqualität zu genießen.
- **Schnellere Weiterleitung**: Optimierte Erkennung von Musiktiteln und zuverlässigere Vorschauen für geteilte Links.

## [1.9.0] - 2026-10-14
- **Favoriten im Verlauf**: Markiere Lieblingssongs direkt im Verlauf mit einem Stern und filtere deine Favoriten jederzeit mit einem Fingertipp.
- **Schnellerer & zuverlässigerer Verlauf**: Grundlegend erneuerte lokale Speicherung für sofortiges Laden und lückenlose Synchronisation über das Teilen-Menü und Kurzbefehle.
- **Einheitliche Suche & Playlists**: Flüssigere Songsuche, Trefferauswahl und Playlist-Übertragung sowie verbesserte Sicherheit bei Aktionscodes.

## [1.8.18] - 2026-10-14
- **SoundCloud als Ziel-Player**: Wähle SoundCloud als bevorzugten Musik-Player aus, um geteilte Songs direkt in der SoundCloud-App zu öffnen.
- **Reichhaltige Link-Vorschauen**: Geteilte Song- und Playlist-Links zeigen in Messengern und sozialen Netzwerken jetzt noch ansprechendere Vorschauen mit direkter Hörprobe.
- **Zuverlässigkeit & Stabilität**: Verbesserte Beständigkeit deiner Einstellungen nach einer Neuinstallation und optimierte Playlist-Übertragung.

## [1.8.17] - 2026-10-13
- **Intelligentere Code-Einlösung**: Automatische Erkennung geteilter Aktionscodes aus Links, mit klareren Statusmeldungen und ausfallsicherem Server-Fallback.
- **Zuverlässigere Verbindung**: Schnelle automatische Fehlerbehandlung und saubere Wiederherstellung bei Netzwerkunterbrechungen.
- **Stabilität & Performance**: Bereinigte Systemprotokolle und optimierte interne Konfigurationsverwaltung.

## [1.8.16] - 2026-10-13
- **Zuverlässiger Offline-Zugriff**: Unterbrechungsfreie Nutzung aller Funktionen auch bei Verbindungsausfällen oder im Funkloch.
- **Lückenloser Verlauf**: Vollständige Synchronisation beim Weiterleiten über das Teilen-Menü, Kurzbefehle oder direkt in der App ohne verlorene Einträge.
- **Mehr Stabilität & Performance**: Optimierte interne Datensynchronisation und verbesserte Hintergrundverarbeitung.

## [1.8.15] - 2026-10-12
- **Verlässliche Weiterleitung**: Schnellere und gleichmäßigere Auflösung von Musik-Links durch optimierten Zwischenspeicher.
- **Stabilere Playlists**: Verbesserte Übertragung und zuverlässigere Verbindungsverwaltung beim Teilen von Playlists.
- **Sicherheit & Härtung**: Erweiterte Absicherung der Lizenzprüfungen und geschützte interne Datenverarbeitung.

## [1.8.14] - 2026-10-12
- **Favoriten bleiben erhalten**: Gespeicherte Favoriten bleiben dauerhaft bestehen – auch wenn derselbe Link erneut geflippt wird.
- **Dauerhafter Verlauf**: Dein Verlauf bleibt nun dauerhaft erhalten und läuft nicht mehr nach einer Woche ab.
- **Stabilität & Sicherheit**: Flüssigeres Fortsetzen der App, sicherer Umgang mit gespeicherten Daten und allgemeine Härtung.

## [1.8.13] - 2026-10-12
- **Zuverlässigere Playlist-Übertragung**: Deutlich verbesserte Stabilität beim Konvertieren großer Playlists (>50 Songs) durch optimiertes Zeitlimit-Handling und schonende Anfragen-Taktung.
- **Schutz vor Abbrüchen**: Bisher gefundene Titel bleiben auch bei unbeständiger Internetverbindung erhalten, anstatt die Übertragung komplett zu verwerfen.
- **Schnellere Übernahme**: Sofortige Zuordnung von Titeln bei übereinstimmendem Quell- und Ziel-Streamingdienst.
- **Fehlerbehebungen & Stabilität**: Allgemeine Optimierungen für eine flüssige Verbindung zu allen unterstützten Musik-Plattformen.

## [1.8.12] - 2026-10-11
- **Zuverlässigere Deezer-Weiterleitung**: Geteilte Deezer-Links öffnen jetzt direkt als Song im gewünschten Musik-Player.
- **Aufgeräumte Suche**: Aktionen im Suchmenü wurden optimiert und für eine klarere Bedienung vereinfacht.
- **Bessere Playlist-Hinweise**: Klare Rückmeldungen und hilfreiche Tipps beim Konvertieren geschützter oder persönlicher Playlists.
- **Fehlerbehebungen & Stabilität**: Allgemeine Verbesserungen für eine reibungslose Musik-Wiedergabe.

## [1.8.11] - 2026-10-10
- **Mehr Sprachen**: Volle Sprachunterstützung für Tschechisch, Finnisch, Ungarisch, Griechisch, Rumänisch und Thailändisch.
- **Verlässliche Player-Auswahl**: Die Schnellauswahl des bevorzugten Musik-Players öffnet sich nun direkt und zuverlässig vor dem Abspielen von Titeln.
- **Stabilere Musik-Wiedergabe**: Verbesserte Weiterleitung und reibungslosere Übergabe an deine Musik-Apps.
- **Sicherheit & Zuverlässigkeit**: Erweiterte Absicherung der gespeicherten Einstellungen und optimierte Fehlerbehandlung im Hintergrund.

## [1.8.10] - 2026-10-10
- **Aufgeräumte Suche & Verlauf**: Song-Einträge in der Suche und im Verlauf bieten jetzt ein übersichtliches Aktionsmenü zum Teilen, Favorisieren und schnellen Kopieren.
- **Direktes Abspielen**: Ein Fingertipp auf Cover oder Titel startet den Song sofort in deinem bevorzugten Musik-Player.
- **Komfortablere Bedienung**: Die Tastatur schließt sich beim Scrollen durch Suchergebnisse jetzt automatisch.

## [1.8.9] - 2026-10-09
- **Direkte Songsuche**: Finde Songs direkt in der App per Titelsuche und öffne sie mit einem Fingertipp in deinem Lieblings-Player.
- **Treffer anpassen**: Wähle bei Bedarf ganz einfach eine alternative Version oder Aufnahme eines Titels aus.
- **Mehr Playlist-Dienste**: Playlists lassen sich jetzt auch für TIDAL und Deezer übertragen.

## [1.8.8] - 2026-10-09
- **QR-Code Freigabe**: Die Anzeige von QR-Codes zum Teilen von Musik-Links steht jetzt wie vorgesehen bei aktivierten erweiterten Funktionen zur Verfügung.
- **Feinschliff & Optimierungen**: Verbesserte Menüführung und Anpassungen für ein noch aufgeräumteres Erscheinungsbild.

## [1.8.7] - 2026-10-09
- **Schnellere Player-Auswahl**: Wechsle deinen bevorzugten Musik-Player jetzt direkt über die Startkarte, wenn mehrere kompatible Apps installiert sind.
- **1-Tap Favoriten**: Markiere Lieblings-Songs und Playlists mit einem Fingertipp im Verlauf und filtere sie im Handumdrehen.
- **QR-Code zum Teilen**: Rufe universelle Musik-Links als praktischen QR-Code auf, um Songs noch einfacher auf anderen Geräten abzuspielen.
- **Intelligente Playlist-Bereinigung**: Doppelte Songs in Playlists werden vor der Übertragung automatisch erkannt und zusammengefasst.
- **Präzisere Song-Zuordnung**: Verbesserte Treffergenauigkeit bei der Suche nach Titeln und Alben über verschiedene Musikdienste hinweg.

## [1.8.6] - 2026-10-09
- **Fehlerbehebungen & Feinschliff**: Verbesserte Erkennung und zuverlässigere Weiterleitung an kompatible Musik-Player.
- **Stabilitätsverbesserungen**: Allgemeine interne Optimierungen für reibungslose Weiterleitungen und Zuverlässigkeit.

## [1.8.5] - 2026-10-08
- **Playlist-Details im Verlauf**: Das Antippen einer Playlist im Verlauf öffnet jetzt wieder die vollständige Übersicht mit allen Teilen und Dateiexport-Optionen, während das Wiedergabe-Symbol auf dem Cover weiterhin die direkte Wiedergabe startet.
- **Playlist-Coveranzeige**: Das Coverbild konvertierter Playlists wird nun zuverlässig im Verlauf und direkt im Kopfbereich des Konvertierungsfensters angezeigt.
- **Teilen & Feinschliff**: Schneller Zugriff auf Playlist-Details über das Menü und aktualisierte Texte in allen unterstützten Sprachen.

## [1.8.4] - 2026-10-08
- **Transparente Playlist-Infos**: Bei der Übertragung umfangreicher Playlists wird jetzt transparent über plattformspezifische Obergrenzen informiert.
- **Präzisere Meldungen**: Verbesserte und verständlichere Hinweise bei Zeitüberschreitungen und großen Titellisten.
- **Korrekturen & Feinschliff**: Aktualisierte Hinweistexte und Fehlerbeschreibungen in allen unterstützten Sprachen.

## [1.8.3] - 2026-10-08
- **Flexiblere Player-Wahl**: Wenn mehrere kompatible Musik-Apps auf deinem Gerät installiert sind, kannst du deinen bevorzugten Standard-Player nun direkt in den Einstellungen festlegen.
- **Erweiterte App-Unterstützung**: Musik-Links öffnen sich jetzt noch zuverlässiger in deinen installierten Lieblings-Apps.

## [1.8.2] - 2026-10-08
- **Stabilitäts-Hotfix**: Ein unerwartetes Problem beim Starten der App wurde behoben, um eine durchgehend zuverlässige Nutzung sicherzustellen.

## [1.8.1] - 2026-10-08
- **Automatische Aktualisierung**: Nach dem Freischalten aller Funktionen wird eine aktive Playlist sofort nahtlos vollständig geladen, ohne erneutes Antippen.
- **Erweiterte Playlist-Erkennung**: Umfangreiche Playlists schöpfen die Obergrenze von bis zu 200 Titeln noch zuverlässiger aus.
- **Flüssigere Wiedergabe**: Zuverlässigere und schnellere Bereitstellung aller Playlist-Teile.

## [1.8.0] - 2026-10-08
- **Große Playlists übertragen**: Playlists mit bis zu 200 Titeln werden jetzt zuverlässig umgewandelt und in handlichen Teilen bereitgestellt.
- **Neuer Dateiexport**: Playlists lassen sich ab sofort als M3U8- oder CSV-Datei sichern und flexibel in externen Media-Playern öffnen.
- **Nahtlose Wiedergabe**: Jeder Teil lässt sich mit einem Fingertipp direkt in deinem Musikdienst starten.

## [1.7.6] - 2026-10-08
- **Persistente Playlist-Konvertierung**: Konvertierte Playlists bleiben jetzt als praktische Karte auf der Startseite sichtbar, bis du sie wegklickst – kein versehentlicher Verlust mehr beim Schließen des Fensters.
- **Direkter Verlaufszugriff**: Ein neues Verlauf-Symbol in der Kopfzeile ermöglicht jetzt den schnellen 1-Tap-Zugriff auf deine zuletzt übertragenen Songs und Playlists.
- **Hintergrund-Sicherheit**: Playlist-Übertragungen laufen auch beim Schließen des Fensters oder bei Sprach- und Designwechseln zuverlässig weiter.
- **Fehlerbehebung**: Ein Problem wurde behoben, durch das das Playlist-Fenster nach dem Wechseln der App-Sprache fälschlicherweise erneut aufpoppte.

## [1.7.5] - 2026-10-07
- **Transparente Playlist-Hinweise**: Eindeutiger Hinweis bei großen Playlists zur aktuellen Obergrenze von 50 Songs ohne Nutzer-Login.
- **Verlässlichere Playlist-Übertragung**: Längere Zeitfenster bei der Konvertierung verhindern vorzeitige Verbindungsabbrüche bei umfangreichen Listen.
- **Feinschliff & Stabilität**: Aussagekräftigere Fehlermeldungen und optimierte Übersetzungen in allen unterstützten Sprachen.

## [1.7.4] - 2026-10-07
- **Flexible Player-Wahl**: Mit der Option „Jedes Mal fragen“ kannst du beim Öffnen oder Teilen eines Songs nun spontan per Schnellauswahl entscheiden, in welcher Musik-App der Titel abgespielt werden soll.
- **Feinschliff & Stabilität**: Flüssigere Bedienung und noch verlässlichere Weiterleitung beim Teilen von Links.

## [1.7.3] - 2026-10-07
- **Intelligente Zielauswahl**: Installierte Musik-Apps stehen auf der Startseite jetzt automatisch oben für noch schnellere Auswahl.
- **Alternative Musikplayer**: Nahtlose Unterstützung für freie Player wie RiMusic, ViMusic und InnerTune.
- **Transparentere Preise**: Jahresangebote zeigen jetzt direkt den rechnerischen Monatspreis und deine tatsächliche Ersparnis an.
- **Meilenstein-Erfolge**: Nach fleißigem Teilen feiern kleine Meilenstein-Karten deine Treue mit direktem Zugang zu Rabattaktionen.
- **Besseres Feedback**: Der Bewertungsdialog erscheint jetzt zu passenderen Momenten und unterbricht dich nicht mehr beim Musikhören.
- **Feinschliff & Stabilität**: Verbesserte Übersetzungen und flüssigere Bedienung.

## [1.7.2] - 2026-10-05
- **Schnellere Weiterleitung**: Optimierte Zwischenspeicherung öffnet Songs spürbar schneller.
- **Intelligente Playlists**: Eigene Playlists öffnen direkt ohne Konvertierungsumweg; klare Hilfe bei Fehlern.
- **Verbindungsaufbau**: Zeitüberschreitungen bieten nun eine direkte Wiederholen-Option.
- **Tastatur-Bedienung**: Alle Dialoge schließen nun per Escape-Taste (ESC).
- **Feinschliff**: Zuverlässigere Link-Erkennung und Stabilitätsverbesserungen.

## [1.7.1] - 2026-10-04
- **Komfortable Tastatur-Bedienung**: Alle Dialoge und Einblendungen lassen sich jetzt bequem mit der Escape-Taste (ESC) schließen.
- **Gehärtete Link- & Domain-Prüfung**: Strikte Domain-Prüfungen verhindern zuverlässig, dass manipulierte oder ungültige Musiklinks die Weiterleitung stören.
- **Transparente Angebotsanzeige**: Eindeutige und einheitliche Darstellung von Aktions- und Vorteilshinweisen in allen Regionen.
- **Feinschliff & Stabilität**: Optimierte Zuverlässigkeit, flüssigere Übergänge und verbesserte Diagnose im Hintergrund.

## [1.7.0] - 2026-10-04
- **Podcast-Unterstützung**: Geteilte Podcast-Episoden und Shows öffnen jetzt direkt in deinem bevorzugten Player mit präziser Show-Erkennung.
- **Schnellere & verlässlichere Link-Erkennung**: Verzögerungsfreie Zwischenablage-Erkennung direkt beim Öffnen der App oder beim Zurückkehren.
- **Präzises Such- & Album-Matching**: Verbessertes Matching bei Titeln mit Sonderzeichen, Emojis, Spotify-Countdowns und offiziellen Alben.
- **Direkter Feedback-Kanal**: Fehlerberichte, Ideen und Vorschläge direkt in der App teilen – datensparsam und ohne Tracking.
- **Fehlerbehebungen & Stabilität**: Umfangreiche Stabilitätsverbesserungen, sauberes Abbruch-Handling und flüssigere Ansichten.

## [1.6.9] - 2026-10-04
- **Schnellere Link-Erkennung**: Verzögerungsfreie Erkennung von Musiklinks in der Zwischenablage direkt beim Öffnen der App oder beim Zurückkehren (#60).
- **Direkter Feedback-Kanal**: Fehlerberichte, Ideen und Feedback direkt in der App absenden – datensparsam und ohne Tracking (#61).
- **Anzeige-Korrekturen**: Behoben, dass Rabatt- und Einführungsangaben in manchen Währungen und Regionen unvollständig dargestellt wurden.
- **Fehlerbehebungen & Stabilität**: Allgemeine Stabilitätsverbesserungen und flüssigere Ansichten.

## [1.6.8] - 2026-10-03
- **Zuverlässigere Link-Erkennung**: Eigene App-Links werden jetzt abgefangen und mit einem hilfreichen Hinweis versehen, stattdessen einen Musiklink zu teilen.
- **Verbesserte Synchronisierung**: Automatische Hintergrund-Wiederherstellung für bestehende Kontostatus und Berechtigungen.
- **Fehlerbehebungen & Stabilität**: Allgemeine Stabilitätsverbesserungen und zuverlässigere Fehlerbehandlung im Hintergrund.

## [1.6.7] - 2026-10-03
- **Spotify Pre-Releases**: Countdown- und Pre-Release-Links von Spotify werden jetzt erkannt. Du kannst das Album direkt in Spotify vormerken oder nach bereits veröffentlichten Singles in deinem Ziel-Player suchen.
- **Präzisere Album-Erkennung**: Offizielle Alben auf YouTube Music werden zuverlässig erkannt und von inoffiziellen Video-Playlists unterschieden.
- **Feinschliff & Stabilität**: Optimierte Link-Bereinigung und schnellere Hintergrund-Auflösung.

## [1.6.6] - 2026-10-03
- **Verständlichere Beschreibungen**: Funktionen erklären jetzt klar, was sie dir bringen – in allen 31 Sprachen.
- **Korrekte Anzeige in jeder Region**: Behoben, dass einige Angaben in manchen Ländern nicht genau stimmten.
- **Rechtliches schneller erreichbar**: Nutzungsbedingungen und Datenschutz sind jetzt an mehr Stellen direkt verlinkt.
- **Feinschliff & Stabilität**: Kleinere Fehlerbehebungen.

## [1.6.5] - 2026-10-02
- **Optimierte Funktionsübersicht**: Übersichtlicher gestaltete Menüs und präzisere Beschreibungen aller Kernfunktionen.
- **Fehlerbehebungen & Stabilität**: Zuverlässigere Aktionsabläufe und geschärfte Fehlerdiagnosen im Hintergrund.
- **Feinschliff**: Aktualisierte Übersetzungen in allen 31 Sprachen und verbesserte Bedienbarkeit im Alltag.

## [1.6.4] - 2026-10-01
- **Flüssigere Link-Auflösung**: Optimiertes Abbruch- und Hintergrund-Handling sorgt dafür, dass Weiterleitungen ohne Unterbrechung oder Verzögerung ausgeführt werden.
- **Höhere Zuverlässigkeit**: Strengeres Fehlerhandling und Hintergrund-Diagnosen garantieren verlässliche Musik-Übergaben.
- **Verbesserte Barrierefreiheit & Touch-Flächen**: Dialoge und interaktive Bedienelemente bieten jetzt noch klareres visuelles Feedback und komfortable Touch-Bereiche.
- **Feinschliff & Stabilität**: Visuelle Anpassungen und optimierte Zuverlässigkeit im Alltag.

## [1.6.3] - 2026-10-01
- **Glasklares Link-Setup**: Präzisere Anleitung zur System-Einrichtung – transparente Erklärung, warum dein installierter Wunsch-Player (z. B. Spotify) in den Systemeinstellungen ausgegraut ist und nicht angewählt werden muss.
- **Transparente Playlist-Hilfe**: Verständliche Erklärung, warum algorithmische Feeds (z. B. Daily Mix) durch SongFlips konsequenten Datenschutz ohne Login nicht umgewandelt werden können, inklusive 5-Sekunden-Tipp.
- **Feinschliff & Stabilität**: Visuelle Anpassungen und optimierte Zuverlässigkeit in allen 31 Sprachen.

## [1.6.2] - 2026-09-30
- **Präzisere Suche & Sonderzeichen**: Sonderzeichen (`+`, `&`, `#`), Doppelpunkte, Anführungszeichen und Emojis in Podcast- und Songtiteln werden jetzt sauber bereinigt, damit Suchergebnisse auf allen Plattformen (Pocket Casts, Apple, Spotify etc.) zuverlässig gefunden werden.
- **Zuverlässigere Weiterleitung**: Verbesserte Fallback-Suchlinks verhindern leere Trefferlisten bei komplexen Titeln.
- **Feinschliff & Stabilität**: Visuelle Anpassungen und optimierte Zuverlässigkeit im Alltag.

## [1.6.1] - 2026-09-30
- **Podcasts aus Zwischenablage**: Kopierte Podcast-Links lassen sich nun direkt mit einem Fingertipp in deinen bevorzugten Player umwandeln und öffnen.
- **Präzisere Podcast-Erkennung**: Zuverlässigere Zuordnung von Podcast-Sendungen und Episodentiteln.
- **Feinschliff & Stabilität**: Optimierte Ladezeiten und flüssiges Abspielen im Alltag.

## [1.6.0] - 2026-09-30
- **Podcasts teilen & anhören**: Geteilte Podcast-Links (Episoden & Shows) öffnen sich ab sofort direkt in deiner bevorzugten App.
- **Zuverlässigere Weiterleitung**: Schnellere und reibungslose Übergabe von Links an deinen Lieblings-Player.
- **Feinschliff & Performance**: Optimierte Ladezeiten und flüssiges Abspielen im Alltag.

## [1.5.4] - 2026-09-30
- **Elegante Aktions-Banner**: Überarbeitetes, dezentes Design mit warmen Gold-Akzenten für saisonale Aktionen.
- **Zuverlässige Weiterleitung**: Schnellere und reibungslose Übergabe von Musik-Links an deinen Lieblings-Player.
- **Feinschliff & Stabilität**: Visuelle Anpassungen und optimierte Zuverlässigkeit im Alltag.

## [1.5.3] - 2026-09-30
- **Aktionen & Neuigkeiten**: Unterstützung für zeitlich begrenzte Specials und Ankündigungen direkt in deiner Sprache.
- **Verbesserte Weiterleitung**: Noch schnellere und reibungslosere Übergabe von Musik-Links an deinen Lieblings-Player.
- **Feinschliff & Stabilität**: Visuelle Verfeinerungen und optimierte Zuverlässigkeit im Alltag.

## [1.5.2] - 2026-09-30
- **Zuverlässige App-Erkennung**: Verbesserte Erkennung installierter Musik-Apps für eine stets exakte Auswahl deines Lieblings-Players.
- **Unterbrechungsfreie Musikwiedergabe**: Geteilte Links öffnen Songs jetzt direkt und ohne störende Abo-Hinweise oder Umwege.
- **Schnellere Weiterleitung**: Allgemeine Optimierungen für ein flüssiges und direktes Abspielen geteilter Musik.

## [1.5.1] - 2026-09-28
- **Cover-Bilder im Verlauf**: Dein Verlauf zeigt jetzt Album- und Song-Cover mit direktem Play-Button.
- **Aufgeräumter Verlauf**: Neu gestaltete Einträge mit 1-Klick-Teilen und schnellem Kopieren von Links.
- **Schnellere Anzeige**: Cover und Song-Infos laden sofort und ohne Verzögerung.

## [1.5.0] - 2026-09-26
- **Playlists konvertieren & teilen**: Ganze Playlists umwandeln, direkt im eigenen Musik-Player öffnen oder als Web-Link mit Freunden teilen.
- **Schneller & Zuverlässiger**: Blitzschnelle Link-Erkennung, sofortige Weiterleitung und automatische Wiederholung bei schwachem Netz.
- **Präziseres Music-Matching**: Noch zuverlässigere Zuordnung von Songs, Alben, Shorts und Links über alle Musikdienste hinweg.
- **Volle Sprachunterstützung**: Alle Schritte und Dialoge vollständig in 31 Sprachen übersetzt.

## [1.4.18] - 2026-09-25
- **Direkte Playlist-Wiedergabe**: Der große Abspielen-Button auf geteilten Playlists startet ab sofort zuverlässig direkt in deiner bevorzugten Musik-App, ganz ohne störende Fehlerseiten oder Unterbrechungen.
- **Schnellere Ladezeiten beim Teilen**: Geteilte Song- und Playlist-Links öffnen sich spürbar schneller, wenn du Musik mit Freunden oder in Social Media teilst.
- **Präzisere Musik-Erkennung**: Verbesserte Zuverlässigkeit beim Finden passender Titel und Künstler über alle Musikdienste hinweg.
- **Feinschliff im Alltag**: Allgemeine Stabilitätsverbesserungen für eine flüssige und verzögerungsfreie Nutzung.

## [1.4.17] - 2026-09-24
- **Differenzierte Playlist-Diagnose**: Automatische Erkennung von privaten oder personalisierten Playlists (z. B. Daily Mix), nicht unterstützten Plattformen und Verbindungs-Timeouts mit klaren Hinweistexten und 1-Klick-Weiterleitung zur Original-Playlist.
- **Zuverlässigere Link-Weiterleitung**: Optimierte Erkennung geteilter Musik-Links von Drittanbieter-Diensten für eine noch stabilere Übergabe an die Ziel-App.
- **Hintergrund- & Ressourcenoptimierung**: Bereinigung interner Ereignisabläufe und intelligentere Statusprüfungen bei der Player-Auswahl für eine sparsamere Ressourcennutzung.

## [1.4.16] - 2026-09-23
- **Vollständige Lokalisierung für den Playlist-Konverter**: Sämtliche Konvertierungsschritte, Statusmeldungen und Teilen-Dialoge stehen nun nahtlos in allen 31 unterstützten Sprachen bereit.
- **Verbesserte Statusanzeige beim Konvertieren**: Behebt hardcodierte Sprachfragmente während der Titelsuche und Queue-Erstellung für ein konsistentes weltweites Nutzungserlebnis.
- **Feinschliff & Zuverlässigkeit**: Allgemeine Optimierungen für eine flüssige und verlässliche Nutzung im Alltag.

## [1.4.15] - 2026-09-22
- **Offline- & Funkloch-Pufferung**: Automatische Zwischenpufferung und intelligenter Retry bei unterbrochener Internetverbindung für ein nahtloses Nutzungserlebnis unterwegs.
- **Automatische Wiederverbindung**: Setzt Link-Weiterleitungen sofort fort, sobald das Netz wieder verfügbar ist – inklusive übersichtlicher Warteanzeige und manuellem Neuversuch.
- **Erweiterte Test-Abdeckung & Datenmodell-Sicherheit**: Umfassende Test-Suites zur Absicherung von Einstellungen, Verlaufshistorie und automatischer Zeitstempel-Korrektur in allen 24 Sprachen.

## [1.4.14] - 2026-09-22
- **Barrierefreiheit & Screenreader-Optimierungen (WCAG AA)**: Vollständige Beschreibungen für alle interaktiven Icons, verbesserte Semantik für Supporter-Tarifkarten sowie vergrößerte Klickflächen für eine komfortable Bedienung.
- **Moderne Build- & Dependency-Basis**: Aktualisierung der zentralen Entwicklungsbibliotheken sowie gehärtete Versions- und Build-Prüfungen.
- **Architektur & Entwickler-Dokumentation**: Dokumentation von Latenz- & Timeout-Budgets sowie erweiterter Setup-Leitfaden im Projekt.

## [1.4.13] - 2026-09-22
- **Player-Erkennung & Start-Hotfix**: Behebt einen kritischen Absturz auf Geräten, auf denen bestimmte Musik-Apps nicht installiert sind.
- **Höhere Ausfallsicherheit**: Gehärtete System- und Cache-Prüfungen für einen unterbrechungsfreien Betrieb auf allen Geräten.

## [1.4.12] - 2026-09-22
- **Stabilitäts-Hotfix beim Start**: Behebt ein Problem, das beim Start der App zu unerwarteten Abstürzen führen konnte.
- **Verbesserte Zuverlässigkeit**: Optimierte interne Zustandsverwaltung für eine noch schnellere und stabilere Nutzung.

## [1.4.11] - 2026-09-22
- **Transparente Preis- und Rabattanzeige**: Verbesserte Darstellung von Aktionspreisen und befristeten Angeboten für SongFlip Supporter.
- **Optimierte Upgrade-Ansicht**: Zuverlässigere Anzeige regionaler Währungsformate und durchgestrichener Vorher-Preise.
- **Feinschliff & Detailverbesserungen**: Allgemeine Stabilitäts- und Darstellungsoptimierungen.

## [1.4.7] - 2026-09-21
- **Einheitliche Multiplatform-Engine**: Vollständige Umstellung der Linkkonvertierung und des Cache-Systems auf den gemeinsamen Kotlin-Multiplatform-Core für identische und blitzschnelle Erkennung.
- **Transparente Lifetime-Preise**: Die Lifetime-Supporter-Preisdarstellung zeigt nun auch bei Sonder- und Einführungsangeboten immer den exakten, aktuellen Betrag.
- **Schlankere Codebasis & Stabilität**: Entfernung redundanter Altlasten für geringeren Speicherbedarf und höhere Zuverlässigkeit bei Weiterleitungen.

## [1.4.6] - 2026-09-21
- **YouTube Shorts Unterstützung**: Geteilte YouTube Shorts werden jetzt direkt als vollwertige Musiktitel in deinem Ziel-Player geöffnet.
- **Bessere Erkennung von Social-Links**: Spotify Blend-, Jam-, Live- und Profil-Links werden unterbrechungsfrei an die Original-App übergeben.
- **Höhere Zuverlässigkeit unterwegs**: Schnellere und stabilere Link-Umwandlung bei schwacher oder wechselnder Internetverbindung.

## [1.4.5] - 2026-09-21
- **Einführungsangebot & Preis-Highlights**: Das Jahresabo hebt nun dynamisch den 50 % Einführungsvorteil für das erste Jahr sowie lokale Währungsbeträge hervor.
- **Stabilität & Zuverlässigkeit**: Zuverlässigere Auflösung aktiver Preisphasen und allgemeine Verfeinerungen für die tägliche Nutzung.

## [1.4.4] - 2026-09-20
- **Reibungsloser Upgrade-Ablauf**: Kauf-Buttons setzen sich beim Schließen des Bezahl-Fensters sofort wieder zurück und bleiben stets klickbar.
- **Schnellerer App-Start**: Optimiertes Laden des Song-Verlaufs im Hintergrund für einen verzögerungsfreien Kaltstart.
- **Bessere Bedienbarkeit**: Größere Tippflächen bei Hinweisfeldern und noch zuverlässigere Playlist-Umwandlungen.

## [1.4.3] - 2026-09-20
- **Moderne Kotlin 2.1 Engine**: Aktualisierte Toolchain auf Kotlin 2.1, offizielles Compose Compiler Plugin und moderne Build-Tools für noch flüssigere UI-Animationen und kürzere Startzeiten.
- **Multiplatform-Optimierungen**: Aktualisierte Netzwerk-, Coroutines- und Serialisierungs-Bibliotheken für schnellere plattformübergreifende Datenverarbeitung.
- **Nahtlose Randlos-Darstellung**: Optimierte Anpassung an moderne Bildschirme und Systemleisten für eine noch elegantere Optik.

## [1.4.2] - 2026-09-20
- **Playlists im Verlauf**: Konvertierte Playlists landen nun mit Titel, Song-Anzahl und speziellem Playlist-Badge in deinem Verlauf – mit 1-Klick-Replay direkt in deiner Musik-App.
- **Automatischer Cloud-Cache-Warmup**: Konvertierte Playlist-Tracks beschleunigen automatisch künftige Weiterleitungen für alle Nutzer auf unter 30 ms.
- **Verbessertes Player-Routing**: Zuverlässigere App-Erkennung für native und modifizierte Musik-Player bei Verlaufsaktionen.

## [1.4.1] - 2026-09-19
- **Blitzschnelle Playlist-Konvertierung**: Optimierter 50-Track-Abgleich mit intelligentem Sofort-Cache für bereits umgewandelte Playlists.
- **Interaktive Play-Buttons**: Einzelne Titel können direkt auf der geteilten Playlist-Webseite in der Markenfarbe des Zieldienstes Probe gehört werden.
- **Animierte Fortschrittsanzeige**: Live-Statusanzeige beim Konvertieren mit visueller Fortschrittsanzeige in der App.
- **Feinschliff & Zuverlässigkeit**: Stabilitätsverbesserungen beim nahtlosen 1-Klick-Import in YouTube Music und Spotify.

## [1.4.0] - 2026-09-19
- **Universeller Playlist-Konverter**: Wandle ganze Playlists von Freunden direkt um und öffne sie in deiner bevorzugten Musik-App.
- **Playlists teilen**: Teile konvertierte Playlists als Web-Link, den jeder mit einem Klick ansehen und importieren kann.
- **Flüssigere Bedienung**: Verbesserte Stabilität und Zuverlässigkeit im Hintergrund.

## [1.3.14] - 2026-09-19
- **Schnellere & Präzisere Song-Erkennung**: Optimierter Abgleich für noch raschere Weiterleitungen und exakte Unterscheidung zwischen einzelnen Titeln und Alben.
- **Zuverlässiger Song-Verlauf**: Blitzschneller und nahtloser Zugriff auf deine kürzlich umgewandelten Songs.

## [1.3.13] - 2026-09-19
- **Präzise Preisanzeige**: Einheitliche und dynamisch lokalisierte Währungsdarstellung für Abonnement-Preise in allen Regionen weltweit.
- **Stabilität & Zuverlässigkeit**: Allgemeine Optimierungen im Hintergrund für den täglichen Gebrauch.

## [1.3.12] - 2026-09-19
- **Ausfallsicheres Öffnen**: Falls ein Song einmal nicht umgewandelt werden kann, öffnet sich automatisch dein Original-Link, damit kein Song verloren geht.
- **Flüssigere Bedienung**: Verbesserte Zuverlässigkeit und Stabilität für den täglichen Musikgenuss.

## [1.3.11] - 2026-09-18
- **Schlanker & Schneller**: Optimierter App-Aufbau für schnellere Ladezeiten und einen noch geringeren Speicherbedarf auf deinem Gerät.
- **Flüssigere Bedienung**: Feinschliff im Hintergrund für noch stabilere und verzögerungsfreie Weiterleitungen.

## [1.3.10] - 2026-09-18
- **Hilfreiche Link-Führung**: Links zu Podcasts und Hörbüchern werden jetzt klar als nicht unterstützt erkannt, mit direkten Optionen zum Öffnen in der Original-App.

## [1.3.9] - 2026-09-18
- **Erweiterte internationale Musik-Links**: Umfassende Unterstützung für weltweite Streaming-Links von Spotify, Tidal, Deezer und Amazon Music.
- **Präzisere Album-Erkennung**: Verbesserte Zuordnung von Alben und Tracks für nahtlose plattformübergreifende Weiterleitungen.

## [1.3.8] - 2026-09-17
- **Erweiterte Player-Erkennung**: Zuverlässige Erkennung alternativer und benutzerdefinierter YouTube Music Player (inkl. RVX und Anddea).
- **Dynamische Intent-Sichtbarkeit**: Optimierte Paket-Sichtbarkeit für reibungslose 1-Klick-Weiterleitungen an modifizierte Musik-Apps.

## [1.3.7] - 2026-09-17
- **Zuverlässigeres Teilen**: Geteilte Kurzlinks werden jetzt noch präziser verarbeitet, damit Freunde immer direkt beim richtigen Song landen.
- **Exakte Hörproben**: Die 30-Sekunden-Vorschau auf Song-Seiten spielt jetzt noch treffsicherer die originale Tonaufnahme ab.
- **Flüssigerer Verlauf**: Dein Song-Verlauf lädt jetzt spürbar geschmeidiger und ohne Verzögerung.
- **Feinschliff & Performance**: Schnellere Erkennung beliebter Titel und verbesserte Stabilität im Hintergrund.

## [1.3.6] - 2026-09-16
- **Verbesserte Player-Erkennung**: Intelligente dynamische Erkennung deiner installierten Musik-Apps für nahtlose 1-Klick-Weiterleitungen.
- **Zuverlässigere Link-Übergabe**: Behebt ein Problem, bei dem auf einigen Geräten wiederholte App-Auswahldialoge auftreten konnten.
- **Stabilität & Performance**: Optimierte Intent-Verarbeitung und Fehlerbehebungen unter der Haube.

## [1.3.5] - 2026-09-16
- **Universelle Song-Links teilen**: Teile Musik-Links direkt, sodass Freunde sie nahtlos auf jedem Streaming-Dienst öffnen können.
- **Schnellere Musik-Erkennung**: Beliebte Songs öffnen sich dank modernem Cloud-Abgleich noch schneller und zuverlässiger.
- **Feinschliff & Performance**: Reibungslosere Bedienung und optimierte Erkennung in allen 31 Sprachen.

## [1.3.4] - 2026-09-16
- **Neue Sprachen**: Vollständige Unterstützung für Traditionelles Chinesisch (Taiwan/Hongkong), Tschechisch, Ungarisch, Finnisch, Griechisch, Rumänisch und Thailändisch.
- **Sprachauswahl & Store-Angleichung**: Nahtlose Synchronisation aller In-App-Texte und Store-Listings auf allen Plattformen.
- **Internationale Store-Assets**: Aktualisierte Screenshots und zertifizierte Store-Beschreibungen für 37 weltweite Regionen.

## [1.3.3] - 2026-09-15
- **Erweiterte Player-Kompatibilität**: Verbesserte Erkennung und Priorisierung alternativer und benutzerdefinierter YouTube Music Installationen.
- **Zuverlässiger App-Start**: Erkennt deine bevorzugte Player-Konfiguration nahtlos und leitet Musik direkt weiter.
- **Feinschliff**: Optimierte Paket-Erkennung für reibungslose Weiterleitungen im Hintergrund.

## [1.3.2] - 2026-09-15
- **SongFlip empfehlen**: Teile SongFlip jetzt direkt aus den Einstellungen mit Freunden und Musikliebhabern.
- **Smart-Link Weiterleitung**: Empfänger werden über den universellen Download-Link automatisch zu ihrem passenden Store geleitet.
- **Mehrsprachig**: Vollständig in allen 24 unterstützten Sprachen verfügbar.

## [1.3.1] - 2026-09-14
- **Klarere Einrichtung**: Dein ausgewählter Musikplayer wird in der Übersicht jetzt sofort als bereit bestätigt.
- **Feinschliff**: Verbesserte Statusanzeigen und noch reibungslosere Bedienung.

## [1.3.0] - 2026-09-13
- **SoundCloud & Bandcamp**: Volle Unterstützung für neue Musikdienste neben deinen bevorzugten Streaming-Playern.
- **Sofortige Musikerkennungs-Links**: Erkannte Songs öffnen sich direkt und zuverlässig in deinem Musikplayer.
- **Flexible Player-Wahl**: Mit „Jedes Mal fragen“ spontan bei jedem Song die gewünschte Musik-App wählen.
- **Intelligentes Teilen**: Erstellt universelle Smart-Links für Freunde statt den Player im Kreis zu öffnen.
- **Mühelose Gutscheineingabe**: Kopierte Codes werden direkt aus Chat-Nachrichten erkannt.
- **Schnellere Wiedergabe**: Verbesserte Linkverarbeitung und noch stabilere Performance.

## [1.2.30] - 2026-09-13
- **Intelligentere Gutscheineingabe**: Eingefügte Gutscheincodes werden automatisch erkannt, auch wenn sie in eine Nachricht kopiert werden, eine Bearbeitung ist nicht erforderlich.
- **Zuverlässige Musik-Links**: Die verbesserte Link-Verwaltung verhindert Verbindungsfehler und stellt sicher, dass deine Musik reibungslos geöffnet wird.
- **Klareres visuelles Feedback**: Interaktive Schaltflächen zeigen jetzt Statusanzeigen an, während Aktionen vorbereitet werden.

## [1.2.29] - 2026-09-12
- **Musik-App flexibel wählen**: Neue optionale Einstellung „Jedes Mal fragen“, mit der du bei jedem Musik-Link direkt auswählen kannst, in welchem Player der Song abgespielt werden soll.
- **Zuverlässige Musikerkennungs-Links**: Per Musikerkennung identifizierte Songs öffnen sich jetzt sofort und reibungslos in deinem bevorzugten Musik-Player.
- **Vollständige Übersetzung**: Die neue Schnellauswahl ist in allen 24 unterstützten Sprachen verfügbar.
