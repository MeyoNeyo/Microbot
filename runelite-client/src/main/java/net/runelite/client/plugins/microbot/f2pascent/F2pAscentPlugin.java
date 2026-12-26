package net.runelite.client.plugins.microbot.f2pascent;

import com.google.inject.Provides;
import java.time.Instant;
import java.util.concurrent.CompletableFuture;
import javax.inject.Inject;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.Player;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.ActorDeath;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.OverheadTextChanged;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.overlay.OverlayManager;

@PluginDescriptor(
        name = F2pAscentPlugin.KHALDOYO + "F2P Ascent",
        description = "Plans a free-to-play account's Lumbridge-to-max route and carries out the steps it can.",
        tags = {"f2p", "quest", "route", "planner", "microbot"},
        enabledByDefault = false
)
@Slf4j
public class F2pAscentPlugin extends Plugin {
    /** The author's mark in the plugin list, in a blue that no mark in {@link PluginDescriptor} has. */
    static final String KHALDOYO = "<html>[<font color=#4D67FF><b>K</b></font>] ";

    @Inject
    private F2pAscentConfig config;

    @Inject
    private F2pAscentScript script;

    @Inject
    private F2pAscentRunner runner;

    @Inject
    private F2pAscentOverlay overlay;

    @Inject
    private OverlayManager overlayManager;

    @Inject
    private Playtime playtime;

    @Inject
    private Client client;

    @Inject
    private DeathLog deaths;

    @Inject
    private AutoLoginSetup autoLoginSetup;

    /** Where the player last stood outside an instance: the grave of a death inside one stands near its entrance. */
    private WorldPoint lastOutside;

    private final Respawn respawn = new Respawn();

    private final BrutusDodger brutusDodger = new BrutusDodger();

    @Provides
    F2pAscentConfig provideConfig(ConfigManager configManager) {
        return configManager.getConfig(F2pAscentConfig.class);
    }

    @Override
    protected void startUp() {
        log.info(F2paLog.format("start", "dryRun", config.dryRun(), "showOverlay", config.showOverlay(),
                "tradeTick", config.tradingUnlockedManual(), "autoLogin", config.autoLogin(),
                "lampSkill", config.lampSkill()));
        if (config.autoLogin()) {
            autoLoginSetup.apply();
        }
        overlayManager.add(overlay);
        script.start(config);
        if (!config.dryRun()) {
            startRunner();
        }
    }

    /** With new helpers each time, so what they gave up on is tried again after a restart. */
    private void startRunner() {
        runner.leaveDomainWith(new LiveDomainExit());
        runner.waitForRespawn(respawn);
        runner.stopSafelyWith(new SafeStop());
        runner.eatWith(new FoodEater());
        runner.useLamps(new LampUser(config::lampSkill));
        runner.prepare(preps(playtime, deaths));
        runner.start();
    }

    /**
     * In the order they get their turn. The walker learns its doors before anything walks. Gear before
     * the grave: worn gear makes room when a grave does not fit in one go. Bones are buried before
     * anything walks off to a bank.
     */
    static Prep[] preps(Playtime playtime, DeathLog deaths) {
        return new Prep[] {new OneWayDoors(), new NoGoZones(), new CutsceneWatcher(), new FortressExit(), new ThalzarExit(),
            new CrandorMap(), new ShipExit(), new DragonShield(), new ElvargExit(),
            new GearKeeper(F2pRoute.GEAR),
            new GraveCollector(deaths), new PlaytimeReader(playtime), new BoneBurier(), new TrainingPacker(F2pRoute.GEAR),
            new NearBanks(new RoomMaker(F2pRoute.build())), new NearBanks(new KitFetcher()), new NearBanks(new ElvargFood())};
    }

    @Override
    protected void shutDown() {
        runner.shutdown();
        script.stop();
        overlayManager.remove(overlay);
        log.info(F2paLog.format("stop"));
    }

    /** Also in a dry run: the grave is still there when F2P Ascent acts again. */
    @Subscribe
    public void onActorDeath(ActorDeath event) {
        Player local = client.getLocalPlayer();
        if (local != null && event.getActor() == local) {
            respawn.died(local.getWorldLocation());
            boolean inInstance = client.getTopLevelWorldView().isInstance();
            deaths.record(inInstance && lastOutside != null ? lastOutside : local.getWorldLocation(), Instant.now());
            CompletableFuture.runAsync(deaths::save);
        }
    }

    @Subscribe
    public void onGameTick(GameTick event) {
        Player local = client.getLocalPlayer();
        if (local != null && !client.getTopLevelWorldView().isInstance()) {
            lastOutside = local.getWorldLocation();
        }
    }

    @Subscribe
    public void onOverheadTextChanged(OverheadTextChanged event) {
        if (!config.dryRun()) {
            brutusDodger.onOverheadText(event);
        }
    }

    @Subscribe
    public void onConfigChanged(ConfigChanged event) {
        if (!F2pAscentConfig.GROUP.equals(event.getGroup())) {
            return;
        }
        if (F2pAscentConfig.AUTO_LOGIN.equals(event.getKey())) {
            log.info(F2paLog.format("config", "autoLogin", config.autoLogin()));
            // Turning it off leaves AutoLogin as it is: it is a separate plugin the user may want on.
            if (config.autoLogin()) {
                autoLoginSetup.apply();
            }
            return;
        }
        if (!F2pAscentConfig.DRY_RUN.equals(event.getKey())) {
            return;
        }
        log.info(F2paLog.format("config", "dryRun", config.dryRun()));
        if (config.dryRun()) {
            runner.shutdown();
        } else {
            startRunner();
        }
    }
}
