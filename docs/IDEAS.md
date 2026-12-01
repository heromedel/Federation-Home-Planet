# Ideas for later

Ideas heromedel has had but not yet decided to build. When one is chosen, it moves to `ROADMAP.md` and gets a plan.
Lettered as in our plans; heromedel's own words first, notes after.

## Idea A: reply chains in the inbox — built (ROADMAP 12)

Some letters come with a Reply button, which brings up a choice of two or more replies. Sometimes replies go back and
forth. For realism, each reply chain waits a set or semi-random number of beacons before the next letter.

Example, from the Federation Shipyard:

> {rank},
>
> We recently got access to some alien technologies and you were nominated to try one of them out. Hopefully it
> doesn't blow up in your face.
>
> Currently we are looking at testing out a new type of swarm missile, or maybe you would be interested in one of
> those crystal guys' weapons we have been reverse engineering.
>
> Hit us back if you wanna volunteer.

The player hits Reply and chooses:

- the swarm missile: 2-5 beacons, then a reply comes in with a claim;
- the crystal weapon: 5-10 beacons before the reply, perhaps offering two crystal choices. Better weapons take longer
  to get; the letter could say it took a while to finish the reverse engineering.

Notes: the station already counts the beacons she jumps to (the voyage log), so the delays can be measured in beacons.
The rescue letter already carries a choice (keep her, or the museum), which a Reply button would build on.

First candidate: **Ancestry** (the Rock crew finds the Crystal's hidden sector; today it simply sends a Heavy Crystal
Mark I). As a chain, the Office of Alien Affairs writes that the Crystal have offered a gift, and asks how to answer:
accept it graciously (the Heavy Crystal arrives in a few beacons), or ask whether the Federation's engineers may study
their weaponry (5-10 beacons while the Crystal deliberate and Engineering works, then a choice of two crystal weapons).

## Idea B: our own achievements and event triggers

Custom triggers for letters or letter chains (ties into Idea A). Examples:

1. A Federation ship (a Kestrel, say) has accepted 50 surrenders in a row without refusing one: a thank-you for
   holding up Federation standards, as a chain of letters or a single achievement letter.
2. A Mantis ship has killed 25 ships' crews through asphyxiation: a random Mantis writes to accuse you of fighting
   like a Slug, and offers to join your crew and bring a crew teleporter to show you how it's done, but only if you
   pay 100 scrap from the Cargo Hold. Possibly a chain of letters, or just one angry one.

The homework is done: `SAVE_SIGNALS.md` lists what the save records and how sure we are of each.
Ideas for the achievements themselves, with their letters and chains: `achievement-and-events-ideas.md` (Idea E).

Notes: triggers have to come from what FTL's save records. Ships defeated, crew joined and lost, sectors, scrap, what's
aboard and the ship type are all visible; how an enemy crew died, or a surrender accepted, may not be, and would need a
nearby trigger the save does show. Letters from aliens writing directly (the Mantis) would widen the cast beyond the
Federation's own offices.

## Idea C: the One Point of Hull — built (ROADMAP 12)

An Engi writes when a ship comes out of a battle with one point of hull, and offers a derelict to restore or a repair
tool. Built as the first reply chain, so Idea A's mechanism exists now; Ancestry is next in line for it.

## Idea D: ships on loan over Long Range Comm. — groundwork only (the Return button asks `vault/Borrowed`)

Players across Long Range Comm. can loan each other ships. The Return button (built for the repair job's Nightjar)
would prep her for an automatic return on the next connection.

Ships loaned to a player cannot be scrapped, sold or auctioned; they can be lost in game and decommissioned. This
applies to human players, not NPC loans or commissions. Not sure about not being able to destroy them, but to get rid
of a borrowed ship there are three options:

1. Hit Return: she's hidden but saved, ready to be sent automatically on the next reconnect with the right player
   (maybe each player's profile has a unique id).
2. Lose her in game.
3. Decommission her to the Junkyard, then open the junk folder manually and delete her outside of the program.

Notes: the repair job's Return button is set up for this. It asks whether the boarded ship is borrowed and from whom
(a mark in her history folder, beside Long Range Comm.'s TradeMark), not whether she's the Nightjar; a loan would
use the same mark, with Long Range Comm.'s escrow as her way home. "The right player" is already possible: each
station has its own random id (`homeplanet.comm.Commander.stationId()`), sent when two stations connect.

## Idea E: crew skills and specialist expeditions — partly built (6.39: each crew member's role and skill count on an expedition; specialist postings still to come)

From heromedel, for later (after testing 4B.83 onwards):

- **Skill levels matter, for the right events.** FTL keeps each crew member's skills (piloting, engines, shields,
  weapons, repair, combat), and an expedition's odds could use them where the event calls for one: a pilot's skill
  in a blind jump, a repair skill on a broken construct, combat in a fight.
- **New kinds of posting, seeking a specialist:** a pilot, an engineer, a repair hand, a tactical officer, a
  hand-to-hand expert, and so on. Skills and race both count: Mantis are trained in melee, Engi in repair. These
  would be new categories of events, still set in sectors where they make lore sense. Example: a pilot needed for the
  Uncharted Nebula, the best result going to a Slug with level 2 piloting.

Notes: the crew's skill levels are in the save (`CrewState`), so the engine could read them the way it reads race;
an event choice might be tagged with the skill it tests, the way `[fight]` is now.

Done in part at 4B.93/94: a choice says what it takes (a race that's good at it: fight, tech, heat, power, airless,
mind; and a skill by name), the crew member best suited takes it on, earns its experience, and makes its bad outcomes
rarer. Specialist postings (a pilot wanted, an engineer wanted) are still to come.

## Idea F: the Refresh button as a small icon (noted 4B.98) — built (a small square button beside Helm)

From heromedel: now that the Space Dock keeps itself current (ROADMAP 27, Plan V), the full labelled **Refresh** button
under the Station heading is rarely needed. Make it a little refresh icon beside the word "Station" in the heading
instead, out of the way but there for the odd time (a file changed by hand, a doubt). The heading folds on a click
(ROADMAP 25), so the icon has to be its own target, not part of the fold.

## Idea G: custom unlock settings for player designed ships (noted 6.26)

From heromedel: "Custom unlock settings for player designed ships"

Notes: as it stands, a ship from Design Ship ticked as a starter ship is listed in Commission in every career from the
start, with no unlock of its own; a remodel of one of FTL's ships follows her base ship's unlock when the career's
unlock rule is on (`CommissionDialog`).

## Idea H: a setting for how a ship is spoken of (noted 6.42) — built (6.42)

From heromedel:

    Setting

    Ship Pronoun: her | him | it

Notes: "she" was never meant as an enforced style (heromedel, 6.42: a ship can be her, it, or the ship). Today the
station's words say "she" and "her" for ships throughout (the letters, the log's lines, the Captain's Log, buttons and
messages), so the setting would mean every such word coming from one place that asks it, and the lore files' words
given a token for it, the way {he} and {his} already follow a crew member's sex in the expedition words.

## Idea I: salvage or rescue a crewless ship (noted 6.64)

From heromedel:

    If a ship is seen to have zero crew members before the save vanishes, thus being gone, a message could arrive
    from the Federation that the ship was left intact, either floating in space or taken by hostiles, and that for
    the cost of 1/4 her value (1/3 on Normal, 1/2 on Hard) the Federation can attempt to salvage or rescue the ship.
    If you can't afford the full amount in scrap, the rest could be taken out of reputation (unless it's set to
    score only).

Notes: the station already brings a ship back from her last kept version when FTL's New Game wrote over her (5.55: the
offer, her fate cleared, what her loss cost given back), so a rescued ship could come home the same way, from her last
kept version but with no crew aboard, as she was found (heromedel: the crew lost stay lost). Her value is the one the station already counts at her difficulty's rate
(`parser.Pricing`).

heromedel, later: Sandbox would need a new setting, like

    Cost to Rescue Abandoned Ship:

Notes: as with the other rules, a career's difficulty would set it (Easy 1/4, Normal 1/3, Hard 1/2) and Sandbox Mode and
a Custom career would choose it.

## Idea J: more crew from expeditions (noted 6.64) — built (6.69)

From heromedel:

    I think instead of a 1 in 20 chance for  the resuer to join it should be like 15-20 and then we could look at other
    events that might return a person such as when you salvage or highjack a ship maybe a 1 in 20 chance they had someone
    on board who wishes to join

Notes: today (`Assignments`, after the rolls) a Rescue job that went well (no one killed, the best roll 16 or more) rolls
a d20 and only a natural 20 brings home a survivor who asks to sign on (`prize = "recruit"`), so 1 in 20 of the good
Rescues. A 15-20 would make it 6 in 20 (30%). The same d20 gives Hijack a ship on a 20 and a part on 15-19, and Salvage
a part on a 20; the new chance for those two would be a roll of its own (1 in 20 on a Hijack or Salvage that went well),
so a party could bring home both a prize and a person. The recruit already exists for this (`Assignments.recruit`: a
volunteer of an unlocked race, one in 20 with a skill; the commander says yes or no; the words in `expeditions.xml`'s
recruit lines), so the job is mostly the rolls and a line or two for "they had someone aboard". Worth a look at how many
crew the fleet gains then, against Post for volunteers.

## Idea K: search fields where there's a lot to look through (noted 6.76)

> search field in appropriate places like the store tab

Notes: the Cargo Bay's Shop tab (weapons, drones, augments and systems for sale) first, as heromedel named it. Other
long lists that could take one: the Trade tab's lists (the ship's and the Cargo Hold's goods and crew), the Junkyard's
parts and derelicts, the Commission list, and the logs (the Captain's Log, a crew member's log, the station log). Each
would filter as the reputation log's Search does (6.76), through `ui.TextSearch.matches`, so every search box in the
station behaves the same: any case, parts of words, the words in order (`docs/STYLE.md`, Search boxes).

## Idea L: a magnifying glass for the Captain's Log (noted 6.76)

> Captains log having a magnifyglass icon to open a search bar

Notes: the other logs have a Search box beside their title since 6.76 (the station log, a ship's voyage log, her Records
window, the reputation log); the Captain's Log was left without one so as not to crowd its page (heromedel). A small
magnifying glass in its corner that opens the box when wanted would keep the page as it is, and the box would search
the same way (`ui.TextSearch`).

## Idea M: highlight and copy the text in any window or log (noted 6.76)

> can you make sure that any window or log lets you highlight and copy from text, im not talking about game buttons and
> stuff just text windows and logs

Notes: already selectable: the Captain's Log, the inbox's letters, both manuals, the debug log, the console and the
Museum's text. Not yet: the station-style logs (`ui/RecordsLog`, drawn rather than text: the station log, the voyage
logs, the reputation log and a ship's Records tabs), the Crew Log (`CrewLogView`, labels), the expedition report cards
(`CrewReport`, drawn) and the Patch window's notes (`PatchDialog.note`, kept from focus). The plan talked over (Plan AT):

1. The station-style logs: a drag highlights whole lines (an entry and its details), and Ctrl+C or a right-click menu
   (Copy, Copy all) copies them as plain text with their time or stardate. One change to `RecordsLog` gives it to every
   log built that way, without losing their look (the coloured tags and dots).
2. The Crew Log: the same drag and copy over a crew member's career lines.
3. Expedition reports: a right-click "Copy report" on each card (too tightly laid out for a drag).
4. The Patch window's notes: selectable like other text.
5. Each checked with a screenshot of a highlight, and the copied text checked.

The pop-up message boxes (about 217 of them) are game prompts rather than text windows, and are left out unless
heromedel wants them too: that would be a larger job of its own.

## Idea N: our own Captain's Edition flag in a ship's save (noted 6.64, Captain)

From heromedel: if a ship is known to have Captain's Edition content, we could insert our own flag into the save, like
`CE_True = 1`, in case we want to make our own safety checks later.

Notes: a fresh CE `continue.sav` has no marker of its own: its strings are only the ship, crew, gear and background
names, and FHP rewrites a save byte for byte, so a flag of ours would survive. What the station could already check
without a flag is the game's `ftl.dat`: CE's holds files named `data/ce_*` (for example `data/ce_ai_assault.xml`), and a
CE save only reads with CE's `ftl.dat` (with vanilla's, the parser stops on the Kestrel's doors). Where a flag would go
and what it would mean is for later; FTL's save has the room we already use for the `fhp.ship.*` and `fhp.boarded.*`
marks (the ship's mark, `vault/ShipMark`).

## Idea O: readers that take any version in their stride (noted 6.86, for 7.10)

From heromedel, after the 7.0 plan:

    Previous: Code specifically to support old versions
    Current Plan: Cut out old code
    What if instead: We change the code to be able to more elegantly hand information from any version without
    cluttered old code

    Maybe future proofing against other complete strips or more elegant log read can be the 7.10 plan

Notes: 7.0 is the full strip (the old-tester code cut, trading at protocol 3). After it, the readers of today's files
could be made tolerant: a field that's missing takes a default, one that isn't known is ignored, so a file from any
later version reads as well as it can with no code kept for it. Log entries would record facts (a ship, a crew member,
housekeeping) and each reader decide where to show them, by a few general rules for kinds it doesn't know, rather than
the entry naming its place (a placement written into old entries could never be changed; heromedel's point). It stops
at files that move or change shape: those are a conversion, and a strip.

## Idea P: the station's art in Steam's library (noted 7.18)

From heromedel, on the Steam Deck: is there a way to fetch or include the Steam banner, icon and such, so the station shows
them by itself once added to Steam?

- **Ai-Generated-Proposal (7.18):** Steam keeps a non-Steam game's art as plain pictures in its folder, under
  `userdata/<Steam id>/config/grid/`, named by the number Steam gave the shortcut (in `shortcuts.vdf`). Five pictures:
  the tall cover (600x900), the wide one (920x430), the banner behind the game's page (1920x620), a logo over it, and the
  icon. Tools such as SteamGridDB and Steam ROM Manager work this way.
- **Ai-Generated-Proposal (7.18):** A Settings button, "Show the station's art in Steam": it finds the station's own
  entry among the non-Steam games, copies its pictures into that folder (adding files only, never editing Steam's list)
  and says to restart Steam. With no entry yet, it says to add the station to Steam first. Windows and Linux alike.
- **Ai-Generated-Proposal (7.18):** The pictures go in the jar beside the station's icon (which already goes up to
  256 pixels). They must be the station's own art, never FTL's: the repo is public. The art is the real work, not the
  code; a first version could put in only the icon.
- **Ai-Generated-Proposal (7.18):** Later, if wanted: the button also adds the station to Steam itself, with Steam
  closed, so no player does it by hand. That edits Steam's list, so it would be a step of its own.

## Idea Q: our own files and FTL's saves, with a middle man between them (noted 7.19)

From heromedel, talking over the Cargo Hold's twins (two Engi of one name and look, one laid up, both hidden):

    In a sense in needs a middle man
    One side reads xml
    then a function or whatever pasrses what is needed or allowed for a save
    then one that can write to a .sav

    in my mind a good plan would put some if nto all the extra info into the save tags

    So it a ship had 6 lines some normal some not, in the cargo bay like this
    1. Vanilla Weapon  2. Vanilla Weapon  3. Vanilla Weapon  4. Vanilla Weapon
    5. Extra Info  6. Custom FHP Ability
    then it would parse into the vanilla save like
    1-4 into correct lines
    5 becomes a tag extrainfo.value
    6 becomes a tag abilityname.value

    although currently im not fully seeing how ots more useful than just have one line hold a ship id and the rest kept
    in the ships records as xml
    same with crew

    but its at least important to know we could, hypothetically save everything into a vanilla save in this odd way

    also I suspect this how some mods probably stored extra augment abilities in a modded version of ftl

Notes:
- Two readers. The station's own files (`cargohold.xml`, a ship's record, a crew member's file) are read by the station's
  reader and need not match FTL in any way; FTL's real saves are read and written by Vhati's parser and must match FTL
  byte for byte. Between them, a middle man turns what the station keeps into what FTL can hold, and back. Today the
  Cargo Hold's file is the station's own (5.84) but is still read back into FTL's shape in memory (`parser/HoldXml`),
  which is why a crew member there has nowhere to keep an ID.
- The tags are FTL's state variables: a name and a number, kept in every save and carried through by FTL untouched when
  it doesn't know them. The station already writes them: a ship's mark (`vault/ShipMark`, `fhp.ship.*` and
  `fhp.boarded.*`, 6.10).
- The pattern heromedel leans to, one tag as a pointer and everything else in the station's XML, fits best: crew aboard
  a real ship could carry `fhp.crew.<slot> = <register id>`, checked against their file (FTL can reorder its crew
  list when someone dies or joins), with the comparison by looks only as the fallback.
- Not needed for the Cargo Hold's twins: that file is the station's own, so the ID goes in it directly (the first step,
  7.20). This idea is the later step, when IDs follow crew onto real ships and back.
- Whether mods stored extra abilities this way is heromedel's guess, not checked.

## When we get to them

Idea A first: the mechanism is small (a Reply button, a choice, a countdown in beacons), and then each chain is just
letters, so two or three chains like the Shipyard's can come early. Idea B is a much larger job (a trigger we can
detect, a balanced reward, letters and a test for each), so it starts with homework: a list of everything the station
can see change in FTL's save from beacon to beacon, to pick achievements from. B's chains can then reuse A's replies.
