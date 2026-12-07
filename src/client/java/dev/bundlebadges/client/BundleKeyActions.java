package dev.bundlebadges.client;

import dev.bundlebadges.bundle.BundleStacks;
import dev.bundlebadges.client.config.ClientConfig;
import dev.bundlebadges.gathering.GatherScope;
import dev.bundlebadges.network.BundleGatherRequest;
import dev.bundlebadges.network.BundleGatherResult;
import dev.bundlebadges.network.BundleSortRequest;
import dev.bundlebadges.network.BundleSortResult;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonInfo;

/** The hover keys for bundle sorting and gathering. */
public final class BundleKeyActions {
    private static final BundleKeyAction SORT = new BundleKeyAction(KeyBindings.SORT_BUNDLE,
            ClientConfig::bundleSortingEnabled,
            hovered -> BundleStacks.isSingleNonEmptyBundle(hovered.slot().getItem()),
            BundleSortRequest.TYPE, BundleSortRequest::new);
    private static final BundleKeyAction GATHER = new BundleKeyAction(KeyBindings.GATHER_BUNDLE,
            ClientConfig::bundleGatheringEnabled,
            hovered -> BundleStacks.isSingleNonEmptyBundle(hovered.slot().getItem())
                    && GatherScope.sources(hovered.menu(), hovered.slot(), Minecraft.getInstance().player).isPresent(),
            BundleGatherRequest.TYPE, BundleGatherRequest::new);

    private BundleKeyActions() {
    }

    public static void initialize() {
        ClientPlayNetworking.registerGlobalReceiver(BundleSortResult.TYPE, (result, context) ->
                context.client().execute(() -> SORT.complete(result.requestId(), result.error())));
        ClientPlayNetworking.registerGlobalReceiver(BundleGatherResult.TYPE, (result, context) ->
                context.client().execute(() -> GATHER.complete(result.requestId(), result.error())));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            SORT.tick(client);
            GATHER.tick(client);
        });
    }

    public static boolean onKeyPress(long window, int action, KeyEvent event) {
        return SORT.onKeyPress(window, action, event) || GATHER.onKeyPress(window, action, event);
    }

    public static boolean onButton(long window, MouseButtonInfo button, int action) {
        return SORT.onButton(window, button, action) || GATHER.onButton(window, button, action);
    }
}
