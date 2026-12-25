# 🎲 Minecraft Party – CrafterTeam (Paper 26.3)

Brettspiel-Modus wie Mario Party: Würfeln, über das Brett laufen, Münzen sammeln, **Sterne kaufen** – und nach jeder Runde ein **Minigame**.
Alle CrafterTeam-Modi stecken als Mini-Version mit drin (Cookies, Zombies, HideAndSeek, MissileWars, BedWars, WorldEvolution) plus klassische Party-Games.
Eigene Menü-Texturen, Icons, 3D-Hüte und Sounds über das mitgelieferte Resourcepack. Anbindung an LobbySystem, BungeeSystem, LuckPerms und PlaceholderAPI.

**Download:** [Releases → latest](https://github.com/conlog06/marioparty-ct/releases/latest) (wird bei jedem Push auf `main` gebaut, der Server holt sich Updates selbst)

## Installation
1. `MarioParty-x.jar` in `plugins/` des Party-Servers legen (Java 21+, Paper 26.3) und starten.
2. Alles wird automatisch gebaut: Wartebereich, Spielbretter und Minigame-Arenen (Welt `marioparty`, leer/void).
3. `resource-pack.host.public-address` (IP/Domain des Servers) eintragen – oder das Pack auf mc-packs.net hochladen und `resource-pack.url` + `sha1` setzen.
4. Optional: `games: 2` für zwei parallele Spiele, `mysql` für Profile in der Datenbank, eigener Wartebereich mit `/mp setlobby`.

## Ablauf
1. **Wartebereich** – Figur (Farbe) wählen, über Brett und Rundenzahl (10/15/20) abstimmen, Profil & Kosmetik-Shop. Start ab 2 Spielern – oder allein mit Bots.
2. **Brett** wird gebaut, Reihenfolge ausgelost, alle starten mit 10 Münzen. Fehlende Plätze füllen **Bots** auf (bis `bots.fill-to`).
3. **Zug:** Item aus der Tasche benutzen → **gegen den Würfelblock springen** (oder Rechtsklick) → Feld für Feld laufen.
   An **Abzweigungen** wählst du Hauptweg oder Abkürzung. Beim Vorbeilaufen: **Stern** (20 Münzen) und **Shop**.
4. **Nach jeder Runde ein Minigame** – vorher Vorschau mit Erklärung und **Bereit-Knopf**. Bei 4 Spielern manchmal **2 gegen 2**.
5. **Letzte 5 Runden = Endspurt:** blaue/rote Felder zählen doppelt.
6. **Ende:** 3 Bonussterne, Siegerehrung mit Siegestanz, Coins & XP – danach zurück in den Wartebereich.

## Spielbretter (alle mit Abkürzung)
| Brett | Felder | Stil |
|---|---|---|
| Pilzwald | 32 + 1 | Gras, Bäume, Riesenpilze |
| Wüstentempel | 28 + 3 | Sand, Kakteen, Sandsteinsäulen |
| Eisgipfel | 28 + 5 | Schnee, Tannen, Eisspitzen |
| Vulkaninsel | 28 + 3 | Schwarzstein, Basaltsäulen, Lavaseen |
| Geisterschloss | 30 + 4 | Tote Bäume, Grabsteine, Seelenlaternen |
| CrafterTeam-Stadt | 28 + 4 | Häuser, Laternen, Drachenstatuen |

## Neu in 2.7
- **4 neue Minigames:** Paintball (Fläche einfärben, auch 2v2), Lasertag, Einer im Köcher (ein Pfeil = ein Kill), Blitzmerker (merken & nachbauen).
- **Bewertungen:** Nach jedem Minigame 👍/👎 im Chat – beliebte kommen öfter dran (`ratings.yml`).
- **Partner-Modus:** In der Minispielabstimmung dafür stimmen (Mehrheit) → Zweierteams; Sterne/Münzen zählen zusammen,
  im Wettrennen reicht ein Partner im Ziel, Team-Minigames mit festen Partnern.
- **Brett-Vorschau:** Karte in Slot 8 des Wartebereichs zeigt das führende Brett.
- **Emotes** auf dem Brett (Papier in der Hotbar), **Anti-AFK** (3 verpasste Würfe → Bot, bis man sich bewegt).
- **Discord-Webhook** (`discord.webhook`) und **Statistik-Webseite** auf `http://<server>:8167/` (`web.*`).

## Wettrennen (wie MC Party auf Cytooxien)
Auf Brettern mit `race: true` (alle Voxel-Party-Bretter) gewinnt, wer zuerst im **Ziel** ist – keine Sterne, keine Münzen.
- Normaler Würfel 1–6. Die besten 3 jedes Minigames bekommen einen Zusatzwürfel für den nächsten Wurf:
  **Gold** (4–6), **Silber** (2–5), **Bronze** (1–3). Duell-Sieger bekommen einen Goldwürfel.
- Zu Beginn würfeln alle gleichzeitig um die Reihenfolge, das Ziel ist mit einer Fahne markiert.
- Ereignisfelder ±1–4, Rot −2, Glück (vor/Würfel/Item), Pech (zurück/Würfel weg), Chance Time (Platztausch), Geist (Tausch mit dem Führenden), Drache −5.
- Ziel automatisch = am weitesten vom Start entfernt, oder `goal: <Feld>` in der Brett-Datei. Alle Bretter: `race.all-boards: true`.

## Wartebereich
Hotbar wie bei MC Party: **Minispielabstimmung** (bis zu 3 Favoriten, die beliebtesten 5 kommen bevorzugt dran),
**Spielerklärung** (Buch), Map-Abstimmung, Figur, Kosmetik, Profil, Verlassen. Dazu ein wechselnder **Hinweis**-Text
(`lobby-hints`), die Countdown-Leiste oben („Das Spiel startet in …“) und das Scoreboard mit Map, Feldern und Modus.

## Selbst laufen
Wie bei Cytooxien: Nach dem Wurf läufst du **selbst** über das Brett. Felder sind runde Plattformen mit Rand, die Wege dazwischen sind begrenzt.
Jedes betretene Feld zählt runter, an Abzweigungen läufst du einfach den Weg, den du willst – rückwärts geht nicht.
Wer zu lange stehen bleibt, wird automatisch weitergezogen (`walk-idle-seconds`). Mit `walk-mode: auto` wird wie früher Feld für Feld gezogen.

## Eigene Maps & Brett-Editor
Jede Map kann ein Brett werden – die Felder werden automatisch erkannt oder von Hand gesetzt:
1. Map-Ordner in das Server-Verzeichnis kopieren (Datapacks der Map entfernen!), dann `/mp board world <Ordner>`.
2. `/mp board create <id> <Name>` und `/mp board scan [Radius]` – erkennt Felder an Markierungsblöcken 1–3 Blöcke unter dem Boden
   (Standard wie bei Voxel-Party-Maps: hellblauer Beton = blau, roter = rot, hellgrüner = Ereignis, oranger = Duell …, einstellbar unter `board-scan.markers`).
3. Aufs Startfeld stellen, zum nächsten Feld schauen: `/mp board orient` – legt die Laufrichtung fest, Abkürzungen werden erkannt.
4. Korrigieren mit `field`, `type`, `remove`, `link`, `unlink`, `start` – jedes Feld zeigt im Editor Nummer, Typ und Nachfolger.
5. `/mp board save` – das Brett erscheint in der Abstimmung (`plugins/MarioParty/boards/<id>.yml`).

**Ganz automatisch:** aufs Startfeld stellen und `/mp board auto <id>` – erkennt alle Felder im Umkreis, schaltet **freies Laufen** ein
(Wege in beide Richtungen, nur zurück aufs letzte Feld ist gesperrt – wie bei Voxel Party) und speichert. Teleporter zwischen Ebenen
können in der Brett-Datei unter `teleports` eingetragen werden.

Eigene Maps gibt es nur einmal: Läuft ein Spiel darauf, ist sie für parallele Spiele gesperrt.

## Felder
| Feld | Wirkung |
|---|---|
| 🟦 Blau | +3 Münzen (Endspurt +6) |
| 🟥 Rot | −3 Münzen (Endspurt −6) |
| 🟩 Ereignis `?` | Glücksrad: Münzregen, Pech, Platztausch, Spendabel, Geschenk, Sternensturm, Rückenwind, Robin Hood |
| 🟧 Shop | Items kaufen (auch beim Vorbeilaufen) |
| ⬛ Duell `⚔` | Gegner wählen, 1-gegen-1-Minigame um je 10 Münzen (gegen Bots: Münzwurf) |
| 🟪 Geist | Gratis 5–15 Münzen klauen – oder für 40 Münzen einen Stern |
| 🟫 Drache | Feueratem, Sternenraub, Drachensteuer, Münzschmelze … oder selten Gnade |
| 🩷 Glück | Münzsack, Gratis-Item, Goldregen, Doppelwürfel (nächster Zug), Sternrabatt (halber Preis) |
| ⬜ Pech | Loch in der Tasche, Item verloren, Spende an den Letzten, 3 Felder zurück, Blitz (−¼ Münzen) |
| 🟨 Chance Time | Drei Walzen: **wer** gibt **wem** **was** – Münzen, einen Stern oder Münzen/Sterne tauschen |
| ★ Stern | wandert nach jedem Kauf weiter |

**Versteckte Blöcke:** Bei jeder Landung kann ein unsichtbarer Block auftauchen – Münzen, ein Item oder (selten) ein Stern (`hidden-block.*`).

**Brett-Ereignisse:** Ab Runde 2 passiert zu Rundenbeginn manchmal etwas auf dem ganzen Brett, je nach Brett unterschiedlich:
Münzregen, Ausverkauf (Shop −50 %), Glücksrunde (Blau doppelt), Lavarunde (Rot doppelt), Sturm (Erster zahlt an Letzten),
Erdrutsch (Platztausch), Sternschnuppe (Stern zieht um), Sternenfest (Stern −5 ●). Eigene Bretter: `events: [SALE, LAVA, …]` in der Brett-Datei.

Abkürzungen sind schneller, bestehen aber vor allem aus Drachen-, Geister- und roten Feldern.

## Items (max. 3, eins pro Zug)
| Item | Preis | Wirkung |
|---|---|---|
| Doppelwürfel | 8 | zwei Würfel |
| Dreifachwürfel | 15 | drei Würfel |
| Turbopilz | 6 | +3 Felder |
| Goldener Würfel | 18 | Augenzahl selbst wählen |
| Diebeshandschuh | 12 | bis zu 10 Münzen stehlen |
| Warp-Röhre | 20 | direkt vor den Stern |

## Minigames (16 + Boss-Finale)
- **Minigame-Roulette:** Vor jedem Minigame laufen die Namen durch, bis eins stehen bleibt.
- **Modi:** Jeder gegen jeden, 2 gegen 2, **1 gegen 3** (bei 4 Spielern; im Punkte-Spiel zählt der Schnitt pro Spieler, beim Versteckspiel sucht der Einzelne), Duell.
- **Wetten:** Im Vorschau-Menü 5 ● auf den Sieger setzen – richtig getippt gibt das Dreifache (`bets.*`).
- **Boss-Finale:** In der letzten Runde kämpfen alle gemeinsam gegen den Riesen-Ravager. Punkte = Schaden, der letzte Treffer gibt Bonus (`boss-finale.*`).

| Minigame | Typ | Duell | 2v2 |
|---|---|---|---|
| Spleef | Last Man Standing, Schaufel + Schneebälle | ✔ | ✔ |
| TNT-Run | 3 Ebenen, Boden verschwindet | | ✔ |
| Sumo | Rückstoß-Stock, Plattform schrumpft | ✔ | ✔ |
| Heiße Kartoffel | TNT per Schlag weitergeben | ✔ | |
| Parkour-Rennen | zufälliger Parcours mit Checkpoints | | |
| Farbenrausch | BlockParty – immer schneller | | ✔ |
| Bogenschießen | Zielscheiben, Gold = +3 | ✔ | ✔ |
| Elytra-Rennen | vom Turm durch Ringe ins Ziel | | |
| Reise nach Jerusalem | Musik stoppt → Goldfeld finden | | |
| Reaktionstest | wer klickt zuerst bei Grün? | ✔ | ✔ |
| **Keksklicker** (Mini-Cookies) | 15 s klicken, Goldkekse +10 | ✔ | ✔ |
| **Zombie-Ansturm** (Mini-Zombies) | Wellen, Brutes, Tod = −3 | | ✔ |
| **Versteckspiel** (Mini-HideAndSeek) | Hider werden zu Blöcken | | |
| **Raketenregen** (Mini-MissileWars) | TNT-Raketen von der Seite und von oben | ✔ | ✔ |
| **Mini-BedWars** | Inseln, Betten, Brücken bauen | ✔ | |
| **Schnell-Bau** (Mini-WorldEvolution) | 4×4-Muster nachbauen, 3 Runden | ✔ | |

Einzelne Minigames lassen sich mit `disabled-minigames` abschalten.

## Profil, Level & Kosmetik
- **Level & XP:** Teilnahme 50, Sieg +100, je Stern +20, je Minigame-Sieg +15, je Duell +10 – ans LobbySystem gemeldet.
- **12 Erfolge** (je 100 Coins + 50 XP) und **3 Tagesquests** pro Tag (je 75 Coins + 40 XP). Profil-Menü über den Kopf in der Hotbar oder `/mp profil`.
- **Kosmetik-Shop** (Smaragd, `/mp shop`), bezahlt mit dem Lobby-Guthaben:
  - **Hüte** (3D im Pack, ohne Pack Vanilla-Ersatz): Partyhut, Krone, Zylinder, Propellermütze, Kochmütze, Pilzkappe
  - **Laufspuren:** Herzen, Noten, Flammen, Funken, Regenbogen, Wolken
  - **Würfel:** Gold, Feuer, Eis, Regenbogen
  - **Siegestänze** (bei Sternen & Sieg): Totem-Wirbel, Konfetti, Donnerschlag, Herzregen
- Lobby-Kisten / Season-Pass: `mp cosmetic give {player} <id>` (Liste: `/mp cosmetic list`) oder Recht `marioparty.cosmetic.<id>`.
- Profile in der **Datenbank des LobbySystems** (automatisch, wenn dort MySQL aktiv ist – Tabelle `mp_profiles`), sonst eigene MySQL-Daten oder `plugins/MarioParty/players/*.json`.

## Mehrere Spiele, Bots, Zuschauer
- `games: N` – N Spiele gleichzeitig, jedes mit eigenem Wartebereich, Brett und Arena. Neue Spieler landen im vollsten Spiel mit Platz; `/mp join <nr>`, `/mp list`. Chat & Tab pro Spiel.
- **Bots** würfeln, kaufen Sterne, nehmen Abkürzungen zum Stern, nutzen Items und fordern Duelle – im Minigame werden sie zufällig platziert.
- **Reconnect:** Wer rausfliegt, wird von einem Bot vertreten (Figur „[offline]“) und übernimmt beim Wiederkommen automatisch wieder.
- **Partys:** Mit BungeeSystem ab 1.12.5 landen Party-Mitglieder im selben Spiel (`party.keep-together`).
- **Siegerehrung:** Podest über dem Startfeld (nur Barrieren + Displays, die Map bleibt unberührt), Konfetti, danach ein Rückblick:
  Meiste Münzen, Minigame-König, Pechvogel, Schatzsucher, Wandersmann, Duellant, Wett-Profi.
- **Musik:** Jedes Brett hat einen eigenen Loop (6 Themen, im Resourcepack). Abschaltbar mit `/mp musik` oder im Profil; Lautstärke über „Musik/Schallplatten“. Eigene Bretter: `music: vulkan`.
- **Saison:** Jeden Monat neu – Punkte für Platzierung und Sterne, `/mp saison`, Coins für die Top 10 beim Monatswechsel (`season.*`).
- **Zuschauer:** Die Kamera folgt automatisch dem Spieler am Zug (im Profil abschaltbar, Shift = frei fliegen).

## Befehle
| Befehl | Recht |
|---|---|
| `/mp join [nr]`, `/mp list`, `/mp profil`, `/mp shop`, `/mp stats [Spieler]`, `/mp top [wins\|stars\|games\|minigame-wins\|xp\|duels]`, `/mp saison`, `/mp musik`, `/mp minigames` | – |
| `/mp start [nr]` · `/mp stop [nr]` | `marioparty.admin` |
| `/mp test <minigame> [nr]` – Minigame im Wartebereich testen | `marioparty.admin` |
| `/mp setlobby` · `/mp resetlobby` · `/mp reload` · `/mp update` | `marioparty.admin` |
| `/mp cosmetic give <Spieler> <id>` · `/mp cosmetic list` | `marioparty.admin` |
| Countdown auf 10 s beim Beitreten | `marioparty.vipstart` |

## Ränge, Tab-Liste & Chat
- **Ränge** wie im ganzen Netzwerk: LuckPerms (Prefix, Suffix, Gewichtung, Meta `name-color`), sonst die `ranks.json` des LobbySystems bzw. dessen Standard-Ränge. Einstellbar mit `ranks.source`.
- **Tab-Liste:** Figurfarbe ■ + Rang-Prefix + Name in Rangfarbe + Clantag (BungeeSystem). Im Spiel ★ Sterne und ● Münzen, sortiert nach Platzierung.
- **Header/Footer** für Wartebereich, Spiel und Zuschauer mit Platzhaltern wie `{round}`, `{board}`, `{turn}`, `{place}`, `{stars}`, `{coins}`, `{rank}`, `{level}`, `{ping}` (`tablist.*`).
- **Nametags** mit Rang-Prefix, im Spiel in Figurfarbe. **Chat** mit Figurfarbe, Rang und Clantag (`chat.format`).

## PlaceholderAPI
`%mp_wins%`, `%mp_games%`, `%mp_stars%`, `%mp_level%`, `%mp_xp%`, `%mp_minigame_wins%`, `%mp_duels%`, `%mp_achievements%`, `%mp_season%`, `%mp_season_points%`, `%mp_season_top_<1-10>_name%`, `%mp_season_top_<1-10>_points%` –
im Spiel zusätzlich `%mp_state%`, `%mp_game%`, `%mp_round%`, `%mp_rounds%`, `%mp_board%`, `%mp_coins%`, `%mp_board_stars%`, `%mp_place%`, `%mp_players%`.

## Netzwerk
- **LobbySystem** (gleicher Server, Modus `game`): Status WAITING/INGAME, Coins/XP/Level, Stats (`game: marioparty`) → `/setleaderboard marioparty_wins`.
- **BungeeSystem:** „Zur Lobby“ auf `network.lobby-server`, Servername & Clantags über `crafterteam:bungee`.

## Resourcepack
Gebaut mit `tools/build_pack.py` (Pillow, NumPy, ffmpeg) → `src/main/resources/marioparty-pack.zip`.
- **14 GUI-Hintergründe** (Font-Trick, `marioparty:gui`): Shop, Stern, Figur, Tasche, Abstimmung, Duell, Rangliste, Goldwürfel, Info, Abzweigung, Geist, Profil, Kosmetik, Minigame-Vorschau
- **30 Icons** als Item-Modelle `marioparty:*`, **6 Hüte** als 3D-Modelle (custom_model_data auf Vanilla-Items)
- **12 Sounds** (Würfel, Münzen, Stern, Schritte, Minigame-Jingles)

Wer das Pack ablehnt, bekommt Vanilla-Menüs, Vanilla-Items und Vanilla-Sounds – nie fehlende Texturen.
