package com.afkfishinghelper;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.OverlayPriority;

public class AfkFishingHelperOverlay extends Overlay
{
	private final Client client;
	private final AfkFishingHelperPlugin plugin;
	private final AfkFishingHelperConfig config;

	@Inject
	public AfkFishingHelperOverlay(Client client, AfkFishingHelperPlugin plugin, AfkFishingHelperConfig config)
	{
		this.client = client;
		this.plugin = plugin;
		this.config = config;
		setPosition(OverlayPosition.DETACHED);
		setLayer(OverlayLayer.ALWAYS_ON_TOP);
		setPriority(OverlayPriority.HIGH);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		boolean showing = plugin.isShowingOverlay();
		boolean flashing = plugin.isFlashing();
		if (!showing && !flashing)
		{
			return null;
		}

		int screenWidth = client.getCanvasWidth();
		int screenHeight = client.getCanvasHeight();
		if (screenWidth <= 0 || screenHeight <= 0)
		{
			return null;
		}

		if (showing)
		{
			// Translucent grey wash over the canvas, like the crab
			// helper's black wash - it hides distractions without
			// touching the game itself. (A true per-pixel desaturation
			// of the game view is not possible from an overlay.)
			// When "Keep inventory visible" is on, the inventory panel
			// is left undimmed so it can be seen and used.
			Color overlayColor = config.overlayColor();
			graphics.setColor(new Color(
				overlayColor.getRed(),
				overlayColor.getGreen(),
				overlayColor.getBlue(),
				config.overlayOpacity()));
			for (Rectangle rect : EtaMath.washRects(screenWidth, screenHeight, inventoryBounds()))
			{
				graphics.fillRect(rect.x, rect.y, rect.width, rect.height);
			}
		}

		if (flashing && plugin.isFlashOn())
		{
			// Full-screen flash on top of the grey wash (or alone,
			// once the grey wash has hidden itself).
			Color flashColor = config.spotFlashColor();
			graphics.setColor(new Color(
				flashColor.getRed(),
				flashColor.getGreen(),
				flashColor.getBlue(),
				config.spotFlashOpacity()));
			graphics.fillRect(0, 0, screenWidth, screenHeight);
		}

		renderText(graphics, screenWidth, screenHeight);
		return new Dimension(screenWidth, screenHeight);
	}

	/** Canvas bounds of the inventory panel, or null if it is not shown. */
	private Rectangle inventoryBounds()
	{
		if (!config.keepInventoryVisible())
		{
			return null;
		}
		// Component IDs, one per viewport mode, for the inventory panel.
		int[] candidates =
		{
			InterfaceID.Inventory.ITEMS,
			InterfaceID.Toplevel.SIDE3,
			InterfaceID.ToplevelOsrsStretch.SIDE3,
			InterfaceID.ToplevelPreEoc.SIDE3
		};
		for (int componentId : candidates)
		{
			Widget widget = client.getWidget(componentId);
			if (widget != null && !widget.isHidden())
			{
				Rectangle bounds = widget.getBounds();
				if (bounds != null && bounds.width > 0 && bounds.height > 0)
				{
					return bounds;
				}
			}
		}
		return null;
	}

	private void renderText(Graphics2D graphics, int canvasWidth, int canvasHeight)
	{
		if (!config.showOverlayText())
		{
			return;
		}
		graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

		String fontName = config.fontFamily().getJavaFontName();
		int fontStyle = config.fontStyle().getJavaFontStyle();

		boolean flashing = plugin.isFlashing();
		String primary = flashing
			? (plugin.isInventoryFullFlash() ? "Inventory full!" : "Fishing spot gone!")
			: plugin.getPrimaryText();
		if (primary != null)
		{
			drawCentred(graphics, primary, canvasWidth, canvasHeight / 2,
				new Font(fontName, fontStyle, config.fontSize()), flashing ? Color.WHITE : mainTextColor());
		}

		String secondary = flashing ? null : plugin.getSecondaryText();
		if (secondary != null)
		{
			int secondarySize = Math.max(12, config.fontSize() * 2 / 3);
			Font secondaryFont = new Font(fontName, Font.PLAIN, secondarySize);
			Color secondaryColor = new Color(config.fontColor().getRed(),
				config.fontColor().getGreen(), config.fontColor().getBlue(), 220);
			drawCentred(graphics, secondary, canvasWidth,
				canvasHeight / 2 + config.fontSize() + 8, secondaryFont, secondaryColor);
		}
	}

	private Color mainTextColor()
	{
		if (plugin.shouldFlash())
		{
			// Flash every 500ms, like the crab helper's low-HP alert.
			boolean flashState = (System.currentTimeMillis() / 500) % 2 == 0;
			return flashState ? Color.YELLOW : Color.BLACK;
		}
		return config.fontColor();
	}

	private void drawCentred(Graphics2D graphics, String text, int canvasWidth, int y, Font font, Color color)
	{
		graphics.setFont(font);
		FontMetrics metrics = graphics.getFontMetrics(font);
		int x = (canvasWidth - metrics.stringWidth(text)) / 2;

		graphics.setColor(Color.BLACK);
		graphics.drawString(text, x + 2, y + 2);
		graphics.setColor(color);
		graphics.drawString(text, x, y);
	}
}
