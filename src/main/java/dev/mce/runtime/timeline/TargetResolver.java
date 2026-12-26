package dev.mce.runtime.timeline;

import dev.mce.data.model.Target;
import dev.mce.data.model.V3;
import java.util.Optional;

/** Resolves camera/look-at targets to scene-space points (eye height included) at a time. */
@FunctionalInterface
public interface TargetResolver {
    Optional<V3> resolve(Target target, double time);
}
