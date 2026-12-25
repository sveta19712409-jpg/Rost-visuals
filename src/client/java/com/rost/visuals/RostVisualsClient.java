package com.rost.visuals;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LightningEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.particle.SimpleParticleType;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.function.Supplier;

public class RostVisualsClient implements ClientModInitializer {
	public static boolean targetHudEnabled = true;
	public static boolean topHpEnabled = true;
	public static int hudTheme = 0;          // 0 = Фиолетовый, 1 = Голубой, 2 = Малиновый, 3 = Золотой
	public static boolean hitParticlesEnabled = true;
	public static int particleStyle = 0;     // 0 = Звёзды, 1 = Магия, 2 = Сердечки
	public static boolean critSoundEnabled = true;
	public static int critSoundMode = 1;     // 1 = Колокольчик, 2 = Аметист, 3 = Опыт
	public static boolean killEffectEnabled = true;
	public static int killEffectMode = 1;    // 1 = Молот Тора, 2 = Золотое копьё, 3 = Неон-салют
	public static boolean hitMarkerEnabled = true;
	public static boolean customSkyEnabled = true;
	public static int skyMode = 1;           // 1 = Закат, 2 = Ночь, 3 = День
	public static boolean fpsBoostEnabled = true;
	public static boolean noHurtCamEnabled = true;

	private static LivingEntity currentTarget = null;
	private static long lastTargetTime = 0L;
	private static float animatedHealth = 20.0f;
	private static KeyBinding menuKey;

	private static long lastHitMarkerTime = 0L;

	private static boolean effectActive = false;
	private static int activeEffectType = 0;
	private static double effX, effY, effZ;
	private static int effTicks = 0;

	@Override
	public void onInitializeClient() {
		loadConfig();

		KeyBinding.Category category = KeyBinding.Category.create(Identifier.of("rostvisuals", "main"));
		menuKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
				"key.rostvisuals.menu",
				InputUtil.Type.KEYSYM,
				GLFW.GLFW_KEY_RIGHT_SHIFT,
				category
		));

		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
				dispatcher.register(ClientCommandManager.literal("rv").executes(context -> {
					MinecraftClient client = MinecraftClient.getInstance();
					client.send(() -> client.setScreen(new PulseModernScreen()));
					return 1;
				}))
		);

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (menuKey.wasPressed()) {
				client.setScreen(new PulseModernScreen());
			}
			if (client.player == null || client.world == null) return;

			if (client.targetedEntity instanceof LivingEntity targeted && targeted != client.player) {
				currentTarget = targeted;
				lastTargetTime = System.currentTimeMillis();
			}

			if (currentTarget != null) {
				if (!currentTarget.isAlive()) {
					triggerKillEffect(client.world, currentTarget);
					currentTarget = null;
				} else if (System.currentTimeMillis() - lastTargetTime > 4000L) {
					currentTarget = null;
				}
			}

			if (effectActive) {
				effTicks++;
				if (activeEffectType == 1) {
					if (effTicks <= 5) {
						double progress = effTicks / 5.0;
						double hammerY = MathHelper.lerp(progress, effY + 12.0, effY + 0.5);
						for (double dx = -0.6; dx <= 0.6; dx += 0.3) {
							for (double dy = 0.0; dy <= 0.6; dy += 0.3) {
								for (double dz = -0.35; dz <= 0.35; dz += 0.35) {
									client.world.addParticleClient(ParticleTypes.END_ROD, effX + dx, hammerY + dy, effZ + dz, 0, -0.2, 0);
								}
							}
						}
						for (double hy = 0.7; hy <= 1.8; hy += 0.25) {
							client.world.addParticleClient(ParticleTypes.ELECTRIC_SPARK, effX, hammerY + hy, effZ, 0, -0.2, 0);
						}
					} else {
						if (effTicks == 6) {
							LightningEntity lightning = new LightningEntity(EntityType.LIGHTNING_BOLT, client.world);
							lightning.refreshPositionAfterTeleport(effX, effY, effZ);
							lightning.setCosmetic(true);
							client.world.addEntity(lightning);

							for (int a = 0; a < 24; a++) {
								double angle = (Math.PI * 2.0 * a) / 24.0;
								client.world.addParticleClient(ParticleTypes.ELECTRIC_SPARK, effX, effY + 0.2, effZ,
										Math.cos(angle) * 0.45, 0.05, Math.sin(angle) * 0.45);
							}
						}
						for (int i = 0; i < 9; i++) {
							double ox = (client.world.random.nextDouble() - 0.5) * 0.9;
							double oz = (client.world.random.nextDouble() - 0.5) * 0.9;
							double oy = client.world.random.nextDouble() * 1.8;
							client.world.addParticleClient(ParticleTypes.SOUL_FIRE_FLAME, effX + ox, effY + oy, effZ + oz, 0, 0.14, 0);
							client.world.addParticleClient(ParticleTypes.ELECTRIC_SPARK, effX + ox, effY + oy, effZ + oz, 0, 0.22, 0);
						}
					}
					if (effTicks >= 22) effectActive = false;
				} else if (activeEffectType == 2) {
					if (effTicks <= 5) {
						double t = effTicks / 5.0;
						for (int step = 0; step <= 14; step++) {
							double p = (step / 14.0) * t;
							double px = MathHelper.lerp(p, effX + 3.5, effX);
							double py = MathHelper.lerp(p, effY + 11.0, effY + 0.8);
							double pz = MathHelper.lerp(p, effZ + 2.5, effZ);
							client.world.addParticleClient(ParticleTypes.WAX_ON, px, py, pz, 0, 0, 0);
						}
					} else {
						for (int i = 0; i < 8; i++) {
							double ox = (client.world.random.nextDouble() - 0.5) * 1.0;
							double oz = (client.world.random.nextDouble() - 0.5) * 1.0;
							client.world.addParticleClient(ParticleTypes.WAX_ON, effX + ox, effY + 0.8, effZ + oz, 0, 0.16, 0);
						}
					}
					if (effTicks >= 18) effectActive = false;
				}
			}

			if (customSkyEnabled) {
				if (skyMode == 1) client.world.getLevelProperties().setTimeOfDay(12850L);
				else if (skyMode == 2) client.world.getLevelProperties().setTimeOfDay(18000L);
				else if (skyMode == 3) client.world.getLevelProperties().setTimeOfDay(6000L);
			}
		});

		AttackEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
			if (world.isClient() && entity instanceof LivingEntity living && entity != player) {
				currentTarget = living;
				lastTargetTime = System.currentTimeMillis();
				lastHitMarkerTime = System.currentTimeMillis();

				boolean isCrit = player.fallDistance > 0.0F
						&& !player.isOnGround()
						&& !player.isClimbing()
						&& !player.isTouchingWater()
						&& !player.hasStatusEffect(StatusEffects.BLINDNESS)
						&& !player.hasVehicle();

				if (isCrit && critSoundEnabled) {
					SoundEvent sound = switch (critSoundMode) {
						case 2 -> SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME;
						case 3 -> SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP;
						default -> SoundEvents.BLOCK_NOTE_BLOCK_BELL.value();
					};
					float pitch = (critSoundMode == 1) ? 1.6f : 1.25f;
					world.playSound(player, living.getX(), living.getY(), living.getZ(), sound, SoundCategory.PLAYERS, 1.0f, pitch);
				}

				if (hitParticlesEnabled) {
					SimpleParticleType type = switch (particleStyle) {
						case 1 -> ParticleTypes.ENCHANT;
						case 2 -> ParticleTypes.HEART;
						default -> ParticleTypes.END_ROD;
					};
					int count = fpsBoostEnabled ? 8 : 14;
					for (int i = 0; i < count; i++) {
						double vx = (world.random.nextDouble() - 0.5) * 0.35;
						double vy = world.random.nextDouble() * 0.25 + 0.05;
						double vz = (world.random.nextDouble() - 0.5) * 0.35;
						world.addParticleClient(type, living.getX(), living.getY() + living.getHeight() * 0.6, living.getZ(), vx, vy, vz);
					}
				}
			}
			return ActionResult.PASS;
		});

		HudElementRegistry.attachElementAfter(
				VanillaHudElements.HOTBAR,
				Identifier.of("rostvisuals", "target_hud"),
				this::renderHud
		);
	}
	private static void triggerKillEffect(ClientWorld world, LivingEntity target) {
		if (!killEffectEnabled) return;
		double x = target.getX();
		double y = target.getY();
		double z = target.getZ();
		MinecraftClient client = MinecraftClient.getInstance();

		if (killEffectMode == 1 || killEffectMode == 2) {
			effX = x;
			effY = y;
			effZ = z;
			effTicks = 0;
			activeEffectType = killEffectMode;
			effectActive = true;
			if (client.player != null) {
				world.playSound(client.player, x, y, z, SoundEvents.ITEM_TRIDENT_THUNDER.value(), SoundCategory.PLAYERS, 1.0f, 1.15f);
			}
		} else if (killEffectMode == 3) {
			for (int i = 0; i < 35; i++) {
				double vx = (world.random.nextDouble() - 0.5) * 0.7;
				double vy = world.random.nextDouble() * 0.65 + 0.1;
				double vz = (world.random.nextDouble() - 0.5) * 0.7;
				world.addParticleClient(ParticleTypes.END_ROD, x, y + 1.0, z, vx, vy, vz);
			}
			if (client.player != null) {
				world.playSound(client.player, x, y, z, SoundEvents.ENTITY_FIREWORK_ROCKET_BLAST, SoundCategory.PLAYERS, 1.0f, 1.2f);
			}
		}
	}

	public static int getAccentColor() {
		return switch (hudTheme) {
			case 1 -> 0xFF00E5FF;
			case 2 -> 0xFFFF2A6D;
			case 3 -> 0xFFFFD166;
			default -> 0xFF7C4DFF; // Неоновый фиолетовый как на референсе
		};
	}

	public static int getSecondaryTextColor() {
		return switch (hudTheme) {
			case 1 -> 0xFFA5F3FC;
			case 2 -> 0xFFFFB3C6;
			case 3 -> 0xFFFFF3B0;
			default -> 0xFFD1C4E9;
		};
	}

	private void renderHud(DrawContext context, RenderTickCounter tickCounter) {
		MinecraftClient client = MinecraftClient.getInstance();
		if (client.player == null || client.options.hudHidden) return;

		int sw = client.getWindow().getScaledWidth();
		int sh = client.getWindow().getScaledHeight();
		int accent = getAccentColor();

		if (hitMarkerEnabled && System.currentTimeMillis() - lastHitMarkerTime < 180L) {
			int cx = sw / 2;
			int cy = sh / 2;
			for (int i = 3; i <= 7; i++) {
				context.fill(cx - i, cy - i, cx - i + 1, cy - i + 1, accent);
				context.fill(cx + i, cy - i, cx + i + 1, cy - i + 1, accent);
				context.fill(cx - i, cy + i, cx - i + 1, cy + i + 1, accent);
				context.fill(cx + i, cy + i, cx + i + 1, cy + i + 1, accent);
			}
		}

		if (topHpEnabled) {
			float myHp = Math.max(0.0f, client.player.getHealth());
			float myAbs = Math.max(0.0f, client.player.getAbsorptionAmount());
			String hpStr = myAbs > 0.0f
					? String.format("❤ %.1f HP (+%.1f)", myHp, myAbs)
					: String.format("❤ %.1f HP", myHp);

			int bw = client.textRenderer.getWidth(hpStr) + 14;
			int bx = sw / 2 - bw / 2;
			int by = 24;

			context.fill(bx, by, bx + bw, by + 15, 0xCC131218);
			context.fill(bx, by + 14, bx + bw, by + 15, accent);
			int textColor = myHp <= 6.0f ? 0xFFFF4D6D : getSecondaryTextColor();
			context.drawCenteredTextWithShadow(client.textRenderer, hpStr, sw / 2, by + 3, textColor);
		}

		if (!targetHudEnabled) return;
		LivingEntity target = currentTarget;
		if (target == null) return;

		int x = sw / 2 + 18;
		int y = sh / 2 + 18;
		int width = 136;
		int height = 40;

		context.fill(x, y, x + width, y + height, 0xCC131218);
		context.fill(x, y, x + width, y + 1, accent);
		context.fill(x, y + height - 1, x + width, y + height, accent);
		context.fill(x, y, x + 1, y + height, accent);
		context.fill(x + width - 1, y, x + width, y + height, accent);

		String name = target.getName().getString();
		if (name.length() > 16) name = name.substring(0, 16);
		context.drawText(client.textRenderer, name, x + 7, y + 6, 0xFFFFFFFF, true);

		float hp = Math.max(0.0f, target.getHealth());
		float maxHp = Math.max(1.0f, target.getMaxHealth());
		animatedHealth = MathHelper.lerp(0.15f, animatedHealth, Math.min(hp, maxHp));

		String hpText = String.format("%.1f HP", hp);
		context.drawText(client.textRenderer, hpText, x + 7, y + 18, getSecondaryTextColor(), true);

		int barX = x + 7;
		int barY = y + 30;
		int barW = width - 14;
		int filledW = (int) (barW * MathHelper.clamp(animatedHealth / maxHp, 0.0f, 1.0f));

		context.fill(barX, barY, barX + barW, barY + 4, 0xFF221F30);
		int barColor = (hp / maxHp) > 0.30f ? accent : 0xFFFF4D6D;
		context.fill(barX, barY, barX + filledW, barY + 4, barColor);
	}

	public static void saveConfig() {
		try {
			Path path = FabricLoader.getInstance().getConfigDir().resolve("rostvisuals.properties");
			Properties props = new Properties();
			props.setProperty("targetHudEnabled", String.valueOf(targetHudEnabled));
			props.setProperty("topHpEnabled", String.valueOf(topHpEnabled));
			props.setProperty("hudTheme", String.valueOf(hudTheme));
			props.setProperty("hitParticlesEnabled", String.valueOf(hitParticlesEnabled));
			props.setProperty("particleStyle", String.valueOf(particleStyle));
			props.setProperty("critSoundEnabled", String.valueOf(critSoundEnabled));
			props.setProperty("critSoundMode", String.valueOf(critSoundMode));
			props.setProperty("killEffectEnabled", String.valueOf(killEffectEnabled));
			props.setProperty("killEffectMode", String.valueOf(killEffectMode));
			props.setProperty("hitMarkerEnabled", String.valueOf(hitMarkerEnabled));
			props.setProperty("customSkyEnabled", String.valueOf(customSkyEnabled));
			props.setProperty("skyMode", String.valueOf(skyMode));
			props.setProperty("fpsBoostEnabled", String.valueOf(fpsBoostEnabled));
			props.setProperty("noHurtCamEnabled", String.valueOf(noHurtCamEnabled));
			try (OutputStream out = Files.newOutputStream(path)) {
				props.store(out, "Rost Visuals Config");
			}
		} catch (Exception ignored) {
		}
	}

	public static void loadConfig() {
		try {
			Path path = FabricLoader.getInstance().getConfigDir().resolve("rostvisuals.properties");
			if (!Files.exists(path)) return;
			Properties props = new Properties();
			try (InputStream in = Files.newInputStream(path)) {
				props.load(in);
			}
			targetHudEnabled = Boolean.parseBoolean(props.getProperty("targetHudEnabled", "true"));
			topHpEnabled = Boolean.parseBoolean(props.getProperty("topHpEnabled", "true"));
			hudTheme = Integer.parseInt(props.getProperty("hudTheme", "0"));
			hitParticlesEnabled = Boolean.parseBoolean(props.getProperty("hitParticlesEnabled", "true"));
			particleStyle = Integer.parseInt(props.getProperty("particleStyle", "0"));
			critSoundEnabled = Boolean.parseBoolean(props.getProperty("critSoundEnabled", "true"));
			critSoundMode = Integer.parseInt(props.getProperty("critSoundMode", "1"));
			killEffectEnabled = Boolean.parseBoolean(props.getProperty("killEffectEnabled", "true"));
			killEffectMode = Integer.parseInt(props.getProperty("killEffectMode", "1"));
			hitMarkerEnabled = Boolean.parseBoolean(props.getProperty("hitMarkerEnabled", "true"));
			customSkyEnabled = Boolean.parseBoolean(props.getProperty("customSkyEnabled", "true"));
			skyMode = Integer.parseInt(props.getProperty("skyMode", "1"));
			fpsBoostEnabled = Boolean.parseBoolean(props.getProperty("fpsBoostEnabled", "true"));
			noHurtCamEnabled = Boolean.parseBoolean(props.getProperty("noHurtCamEnabled", "true"));
		} catch (Exception ignored) {
		}
	}

	// Современное окно в стиле Pulse: вкладки сверху, карточки в 2 колонки с тумблерами и кнопкой "..."
	public static class PulseModernScreen extends Screen {
		private record Card(String name, Supplier<String> subMode, Supplier<Boolean> enabled, Runnable toggle, Runnable cycleMode) {}
		private int currentTab = 0; // 0 = Visuals, 1 = HUD, 2 = Utilities

		public PulseModernScreen() {
			super(Text.literal("Rost Visuals"));
		}

		private List<Card> getCardsForTab() {
			List<Card> list = new ArrayList<>();
			if (currentTab == 0) {
				list.add(new Card("Kill Effect", () -> switch (killEffectMode) {
					case 2 -> "Golden Spear";
					case 3 -> "Neon Burst";
					default -> "Thor Hammer";
				}, () -> killEffectEnabled, () -> killEffectEnabled = !killEffectEnabled, () -> killEffectMode = (killEffectMode % 3) + 1));

				list.add(new Card("Hit Particles", () -> switch (particleStyle) {
					case 1 -> "Magic";
					case 2 -> "Hearts";
					default -> "Stars";
				}, () -> hitParticlesEnabled, () -> hitParticlesEnabled = !hitParticlesEnabled, () -> particleStyle = (particleStyle + 1) % 3));

				list.add(new Card("Custom Sky", () -> switch (skyMode) {
					case 2 -> "Night";
					case 3 -> "Day";
					default -> "Sunset";
				}, () -> customSkyEnabled, () -> customSkyEnabled = !customSkyEnabled, () -> skyMode = (skyMode % 3) + 1));

				list.add(new Card("Crit Sound", () -> switch (critSoundMode) {
					case 2 -> "Amethyst";
					case 3 -> "XP Orb";
					default -> "Bell";
				}, () -> critSoundEnabled, () -> critSoundEnabled = !critSoundEnabled, () -> critSoundMode = (critSoundMode % 3) + 1));
			} else if (currentTab == 1) {
				list.add(new Card("Target HUD", () -> "Pulse Bar", () -> targetHudEnabled, () -> targetHudEnabled = !targetHudEnabled, null));
				list.add(new Card("Top Health", () -> "Center", () -> topHpEnabled, () -> topHpEnabled = !topHpEnabled, null));
				list.add(new Card("Crosshair Hit", () -> "Marker", () -> hitMarkerEnabled, () -> hitMarkerEnabled = !hitMarkerEnabled, null));
				list.add(new Card("Client Theme", () -> switch (hudTheme) {
					case 1 -> "Cyan";
					case 2 -> "Crimson";
					case 3 -> "Gold";
					default -> "Violet";
				}, () -> true, () -> hudTheme = (hudTheme + 1) % 4, () -> hudTheme = (hudTheme + 1) % 4));
			} else {
				list.add(new Card("No Hurt Cam", () -> "PvP View", () -> noHurtCamEnabled, () -> noHurtCamEnabled = !noHurtCamEnabled, null));
				list.add(new Card("FPS Boost", () -> "No Clouds", () -> fpsBoostEnabled, () -> fpsBoostEnabled = !fpsBoostEnabled, null));
			}
			return list;
		}

		@Override
		public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
			context.fill(0, 0, this.width, this.height, 0x3508080C);
		}

		@Override
		public void render(DrawContext context, int mouseX, int mouseY, float delta) {
			this.renderBackground(context, mouseX, mouseY, delta);

			int winW = Math.min(430, this.width - 28);
			int winH = 205;
			int wx = (this.width - winW) / 2;
			int wy = (this.height - winH) / 2 - 8;
			int accent = getAccentColor();

			// Основное тёмно-графитовое окно + тонкая обводка
			context.fill(wx, wy, wx + winW, wy + winH, 0xEA131218);
			context.fill(wx, wy, wx + winW, wy + 1, 0xFF282634);
			context.fill(wx, wy + winH - 1, wx + winW, wy + winH, 0xFF282634);
			context.fill(wx, wy, wx + 1, wy + winH, 0xFF282634);
			context.fill(wx + winW - 1, wy, wx + winW, wy + winH, 0xFF282634);

			// Верхняя шапка с вкладками: Visuals | HUD | Utilities
			context.fill(wx + 1, wy + 1, wx + winW - 1, wy + 28, 0xFF17161E);
			context.drawText(this.textRenderer, "⚡", wx + 12, wy + 10, accent, false);

			String[] tabs = {"Visuals", "HUD", "Utilities"};
			int tabX = wx + 32;
			for (int i = 0; i < tabs.length; i++) {
				boolean active = (currentTab == i);
				context.drawText(this.textRenderer, tabs[i], tabX, wy + 10, active ? 0xFFFFFFFF : 0xFF6E6D7A, false);
				if (active) {
					int tw = this.textRenderer.getWidth(tabs[i]);
					context.fill(tabX, wy + 25, tabX + tw, wy + 27, accent);
				}
				tabX += this.textRenderer.getWidth(tabs[i]) + 18;
			}

			// Кнопка закрытия справа в шапке
			context.drawText(this.textRenderer, "✕", wx + winW - 18, wy + 10, 0xFF8A8999, false);

			// Карточки модулей в 2 колонки с тумблерами
			List<Card> cards = getCardsForTab();
			int pad = 12;
			int gap = 10;
			int cardW = (winW - pad * 2 - gap) / 2;
			int cardH = 34;

			for (int i = 0; i < cards.size(); i++) {
				Card c = cards.get(i);
				int col = i % 2;
				int row = i / 2;
				int cx = wx + pad + col * (cardW + gap);
				int cy = wy + 38 + row * (cardH + 8);
				boolean on = c.enabled().get();

				context.fill(cx, cy, cx + cardW, cy + cardH, 0xFF1B1A22);
				int border = on ? 0x557C4DFF : 0xFF252430;
				context.fill(cx, cy, cx + cardW, cy + 1, border);
				context.fill(cx, cy + cardH - 1, cx + cardW, cy + cardH, border);
				context.fill(cx, cy, cx + 1, cy + cardH, border);
				context.fill(cx + cardW - 1, cy, cx + cardW, cy + cardH, border);

				context.drawText(this.textRenderer, c.name(), cx + 10, cy + 8, on ? 0xFFFFFFFF : 0xFF7B7A88, false);
				context.drawText(this.textRenderer, c.subMode().get(), cx + 10, cy + 20, on ? getSecondaryTextColor() : 0xFF52515E, false);

				// Тумблер (Toggle Switch) справа
				int swW = 24;
				int swH = 12;
				int sx = cx + cardW - swW - 10;
				int sy = cy + (cardH - swH) / 2;
				context.fill(sx, sy, sx + swW, sy + swH, on ? accent : 0xFF2D2C38);
				int knobX = on ? (sx + swW - 10) : (sx + 2);
				context.fill(knobX, sy + 2, knobX + 8, sy + swH - 2, 0xFFFFFFFF);

				if (c.cycleMode() != null) {
					context.drawText(this.textRenderer, "...", sx - 18, sy + 2, 0xFF8A8999, false);
				}
			}

			// Нижний док-бар вкладок
			int dockW = 132;
			int dockH = 24;
			int dx = (this.width - dockW) / 2;
			int dy = wy + winH + 6;
			context.fill(dx, dy, dx + dockW, dy + dockH, 0xEA16151E);
			String[] icons = {"✦", "▣", "⚙"};
			for (int i = 0; i < 3; i++) {
				int ix = dx + 6 + i * 41;
				int iy = dy + 3;
				if (currentTab == i) {
					context.fill(ix, iy, ix + 36, iy + 18, accent);
				}
				context.drawCenteredTextWithShadow(this.textRenderer, icons[i], ix + 18, iy + 5, currentTab == i ? 0xFFFFFFFF : 0xFF7B7A88);
			}
		}

		@Override
		public boolean mouseClicked(Click click, boolean doubled) {
			double mouseX = click.x();
			double mouseY = click.y();

			int winW = Math.min(430, this.width - 28);
			int winH = 205;
			int wx = (this.width - winW) / 2;
			int wy = (this.height - winH) / 2 - 8;

			if (mouseX >= wx + winW - 26 && mouseX <= wx + winW && mouseY >= wy && mouseY <= wy + 28) {
				this.close();
				return true;
			}

			String[] tabs = {"Visuals", "HUD", "Utilities"};
			int tabX = wx + 32;
			for (int i = 0; i < tabs.length; i++) {
				int tw = this.textRenderer.getWidth(tabs[i]) + 10;
				if (mouseX >= tabX - 4 && mouseX <= tabX + tw && mouseY >= wy && mouseY <= wy + 28) {
					currentTab = i;
					return true;
				}
				tabX += this.textRenderer.getWidth(tabs[i]) + 18;
			}

			int dockW = 132;
			int dockH = 24;
			int dx = (this.width - dockW) / 2;
			int dy = wy + winH + 6;
			if (mouseX >= dx && mouseX <= dx + dockW && mouseY >= dy && mouseY <= dy + dockH) {
				int idx = (int) ((mouseX - dx - 6) / 41);
				if (idx >= 0 && idx < 3) {
					currentTab = idx;
					return true;
				}
			}

			List<Card> cards = getCardsForTab();
			int pad = 12;
			int gap = 10;
			int cardW = (winW - pad * 2 - gap) / 2;
			int cardH = 34;

			for (int i = 0; i < cards.size(); i++) {
				Card c = cards.get(i);
				int col = i % 2;
				int row = i / 2;
				int cx = wx + pad + col * (cardW + gap);
				int cy = wy + 38 + row * (cardH + 8);

				if (mouseX >= cx && mouseX <= cx + cardW && mouseY >= cy && mouseY <= cy + cardH) {
					int sx = cx + cardW - 34;
					if (c.cycleMode() != null && mouseX >= sx - 24 && mouseX < sx) {
						c.cycleMode().run();
					} else {
						c.toggle().run();
					}
					saveConfig();
					return true;
				}
			}

			if (mouseX < wx || mouseX > wx + winW || mouseY < wy || mouseY > dy + dockH) {
				this.close();
				return true;
			}

			return super.mouseClicked(click, doubled);
		}

		@Override
		public boolean shouldPause() {
			return false;
		}
	}
}

