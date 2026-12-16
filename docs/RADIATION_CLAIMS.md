# Radiation and WGCore claims

NTM records radiation contributions by faction in each loaded chunk, or by section when PRISM is enabled. A player with no faction uses their player ID. WGCore checks the current rights of the stored party. Existing reactors without placement records use their origin claim when available. Unattributed environmental radiation stays separate and uses WGCore's existing same-territory and zone boundary rule.

## Behaviour

| Situation | Result |
| --- | --- |
| A barrel in wilderness beside a foreign claim | Emissions spread through wilderness. Entry into the claim requires current radiation permission for the source party. |
| A reactor in its faction's ordinary claim | Its faction's radiation stays active, including during occupation. Building and explosion rights still follow the original rules. |
| Assault or capture | WGCore checks the actual participants, offensive mode and claim type. A declaration alone does not open all claims. |
| Peace, cooldown or loss of access | On the next radiation read or diffusion pass, NTM discards contributions that no longer have permission before spreading the remainder. Loaded cells update every 20 server ticks. Unloaded cells are checked when used again. |
| Pre-upgrade chunk with one saved number | The original total is preserved as environmental radiation. Its historical ownership cannot be reconstructed. |

Cleanup affects environmental radiation in the protected territory. It does not cure previously absorbed doses, undo terrain changes, erase the attacker's sources in wilderness, or restore destroyed blocks. An unloaded cell is evaluated against the permissions in effect when it returns. No history of wars that began and ended entirely while unloaded is stored.

## Coverage and verification

The review covered the default handler and PRISM, explosion terrain filtering and delayed chunk work, direct exposure, fallout and biome changes, barrels, reactor emissions and debris, radioactive gas movement and fluid propagation. Each source needs its own attribution when creating a secondary effect. For new remote emitters, use the actor-aware increment or the machine-origin helper. The position-only increment is for local emitters.

NTM's tests exercise diffusion, mixed doses, old data, save and reload, scrubbers and PRISM boundary decisions. WGCore tests exercise territory permissions, including an active assault, a third faction, occupation, safe zones and war termination. A separate local check connected the compiled WGCore permission service to the NTM diffusion method and NBT round trip. These checks did not launch a multiplayer server.

For a staging test, compare a stationary Geiger counter inside each claim with the dose already accumulated by a player. Use a wilderness border at negative coordinates, two conflicting factions and a neutral third faction. Check a barrel outside the claim and a domestic reactor inside it before, during and after assault. Repeat with a chunk unload and server restart. Verify that an ongoing fallout event stops updating the protected claim and that domestic sources remain active. Check any pack-specific block movers and third-party emitters separately, as they may bypass normal placement events.

## Server cost

The default handler uses one cell per affected chunk. PRISM uses up to 16 sections, with three arrays of 16 shielding values per section and periodic block scans. It also saves shielding information. The two modes have separate save keys. Keep the existing mode when updating an established world. No server TPS benchmark was performed.
