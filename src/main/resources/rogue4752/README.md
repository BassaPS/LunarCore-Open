Classic Simulated Universe (Rogue) compatibility module

LunarCore by Melledy and contributors
https://github.com/Melledy/LunarCore/tree/1fbe53089576400f9786efaa6fcf3d2c343b4a19
License: GNU Affero General Public License, version 3.
The bundled rogue4752/RogueMapGen.json is copied verbatim from data/RogueMapGen.json at that commit.
The room/buff lifecycle and action-result notification design are adapted from its game/rogue and packet code.
The license text is retained as LunarCore-main-1fbe5308-AGPL-3.0.txt.

March7thHoney by Mar7thDev and contributors
https://github.com/Mar7thDev/March7thHoney
License: GNU Affero General Public License, version 3.
The local reference checkout contains additional local changes; it is not represented as unmodified upstream.
Its native protocol semantic naming and current room/door/draft policies were consulted.
The license text is retained as March7thHoney-local-reference-AGPL-3.0.txt.
Exact consulted source hashes are recorded in the accompanying build artifacts under rogue-classic-20261125-v1/reference-source-check.json.

Local modifications: compatibility with the current 4.7.52 native descriptor/resources; additive player checkpoint model;
scoped loaders, failure rollback, strict pending selection validation, explicit unsupported replies and user tutorial policy.
These references are community server implementations and do not establish official server internals.
