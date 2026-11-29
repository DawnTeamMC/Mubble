package fr.hugman.mubble.platformer.sim;

import fr.hugman.mubble.platformer.cue.CueEvent;
import fr.hugman.mubble.platformer.move.PlatformerMove;

/**
 * Something that happened during a step: the client plays cues, the server charges exhaustion and
 * counts statistics.
 */
public record MoveEvent(CueEvent type, PlatformerMove move, double intensity) {
}
