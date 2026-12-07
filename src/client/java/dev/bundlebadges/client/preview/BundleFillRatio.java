package dev.bundlebadges.client.preview;

import org.apache.commons.lang3.math.Fraction;

/** Item Interactions' bundle preview, which keeps how full the bundle is instead of its capacity. */
public interface BundleFillRatio {
    /** The bundle's weight relative to its capacity. */
    Fraction bundleBadges$fillRatio();
}
