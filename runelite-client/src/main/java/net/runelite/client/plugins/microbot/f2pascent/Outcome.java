package net.runelite.client.plugins.microbot.f2pascent;

import lombok.Value;

/** A {@link Check} plus the text shown to the user, with progress where there is any ("Mining 5/10"). */
@Value
public class Outcome {
    Check check;
    String detail;
}
