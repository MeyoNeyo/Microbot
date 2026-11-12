package net.runelite.client.plugins.aloraprobe;

import com.google.inject.Inject;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.events.GameStateChanged;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;

@PluginDescriptor(name = "Alora Probe", description = "Read-only compatibility probe", enabledByDefault = true)
public class AloraProbePlugin extends Plugin
{
	private static final String OUT = System.getProperty("probe.out", "alora-probe.log");

	@Inject
	private Client client;

	private void log(String s)
	{
		try
		{
			Files.write(Paths.get(OUT), (s + System.lineSeparator()).getBytes(),
				StandardOpenOption.CREATE, StandardOpenOption.APPEND);
		}
		catch (Exception ignored)
		{
		}
	}

	@Override
	protected void startUp()
	{
		log("startUp OK");
		log("client class = " + client.getClass().getName());
		log("interfaces = " + java.util.Arrays.toString(client.getClass().getInterfaces()));
		log("revision = " + client.getRevision());
		log("gameState = " + client.getGameState());
		log("world = " + client.getWorld());
		log("java = " + System.getProperty("java.version"));
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged e)
	{
		log("gameState -> " + e.getGameState());
	}
}
