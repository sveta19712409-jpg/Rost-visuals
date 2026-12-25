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
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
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
import java.util.Properties;

public class RostVisualsClient implements ClientModInitializer {
	public static boolean targetHudEnabled = true;
	public static boolean topHpEnabled = true;
	public static int hudTheme = 0;          // 0 = Фиолетовый, 1 = Голубой, 2 = Малиновый, 3 = Золотой
	public static boolean hitParticlesEnabled = true;
	public static int particleStyle = 0;     // 0 = Звёзды, 1 = Магия, 2 = Сердечки
	public static int critSoundMode = 1;     // 0 = Стандарт, 1 = Колокольчик, 2 = Аметист, 3 = Опыт
	public static int killEffectMode = 1;    // 0 = ВЫКЛ, 1 = Молот Тора, 2 = Золотое копьё, 3 = Неон-салют
	public static boolean hitMarkerEnabled = true;
	public static int skyMode = 1;           // 0 = Сервер, 1 = Закат, 2 = Ночь, 3 = День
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
					client.send(() -> client.setScreen(new PulseMenuScreen()));
					return 1;
				}))
		);

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (menuKey.wasPressed()) {
				client.setScreen(new PulseMenuScreen());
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

			if (skyMode == 1) {
				client.world.getLevelProperties().setTimeOfDay(12850L);
			} else if (skyMode == 2) {
				client.world.getLevelProperties().setTimeOfDay(18000L);
			} else if (skyMode == 3) {
				client.world.getLevelProperties().setTimeOfDay(6000L);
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

				if (isCrit && critSoundMode > 0) {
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
		if (killEffectMode == 0) return;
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
			default -> 0xFF9D4EDD;
		};
	}

	public static int getSecondaryTextColor() {
		return switch (hudTheme) {
			case 1 -> 0xFFA5F3FC;
			case 2 -> 0xFFFFB3C6;
			case 3 -> 0xFFFFF3B0;
			default -> 0xFFE0AAFF;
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

			int bw = client.textRenderer.getWidth(hpStr) + 16;
			int bx = sw / 2 - bw / 2;
			int by = 8;

			context.fill(bx, by, bx + bw, by + 16, 0xCC12121C);
			context.fill(bx, by + 15, bx + bw, by + 16, accent);
			int textColor = myHp <= 6.0f ? 0xFFFF4D6D : getSecondaryTextColor();
			context.drawCenteredTextWithShadow(client.textRenderer, hpStr, sw / 2, by + 4, textColor);
		}

		if (!targetHudEnabled) return;
		LivingEntity target = currentTarget;
		if (target == null && client.currentScreen instanceof PulseMenuScreen) {
			target = client.player;
		}
		if (target == null) return;

		int x = sw / 2 + 16;
		int y = sh / 2 + 16;
		int width = 140;
		int height = 42;

		context.fill(x, y, x + width, y + height, 0xCC12121C);
		context.fill(x, y, x + width, y + 1, accent);
		context.fill(x, y + height - 1, x + width, y + height, accent);
		context.fill(x, y, x + 1, y + height, accent);
		context.fill(x + width - 1, y, x + width, y + height, accent);

		String name = target.getName().getString();
		if (name.length() > 16) name = name.substring(0, 16);
		context.drawText(client.textRenderer, name, x + 8, y + 7, 0xFFFFFFFF, true);

		float hp = Math.max(0.0f, target.getHealth());
		float maxHp = Math.max(1.0f, target.getMaxHealth());
		animatedHealth = MathHelper.lerp(0.15f, animatedHealth, Math.min(hp, maxHp));

		String hpText = String.format("%.1f HP", hp);
		context.drawText(client.textRenderer, hpText, x + 8, y + 19, getSecondaryTextColor(), true);

		int barX = x + 8;
		int barY = y + 31;
		int barW = width - 16;
		int filledW = (int) (barW * MathHelper.clamp(animatedHealth / maxHp, 0.0f, 1.0f));

		context.fill(barX, barY, barX + barW, barY + 5, 0xFF282438);
		int barColor = (hp / maxHp) > 0.30f ? accent : 0xFFFF4D6D;
		context.fill(barX, barY, barX + filledW, barY + 5, barColor);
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
			props.setProperty("critSoundMode", String.valueOf(critSoundMode));
			props.setProperty("killEffectMode", String.valueOf(killEffectMode));
			props.setProperty("hitMarkerEnabled", String.valueOf(hitMarkerEnabled));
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
			critSoundMode = Integer.parseInt(props.getProperty("critSoundMode", "1"));
			killEffectMode = Integer.parseInt(props.getProperty("killEffectMode", "1"));
			hitMarkerEnabled = Boolean.parseBoolean(props.getProperty("hitMarkerEnabled", "true"));
			skyMode = Integer.parseInt(props.getProperty("skyMode", "1"));
			fpsBoostEnabled = Boolean.parseBoolean(props.getProperty("fpsBoostEnabled", "true"));
			noHurtCamEnabled = Boolean.parseBoolean(props.getProperty("noHurtCamEnabled", "true"));
		} catch (Exception ignored) {
		}
	}

	public static class PulseMenuScreen extends Screen {
		public PulseMenuScreen() {
			super(Text.literal("Rost Visuals"));
		}

		@Override
		protected void init() {
			int cx = this.width / 2 - 110;
			int sy = this.height / 2 - 114;
			int w = 220;
			int h = 17;

			this.addDrawableChild(ButtonWidget.builder(getTargetText(), b -> {
				targetHudEnabled = !targetHudEnabled;
				b.setMessage(getTargetText());
				saveConfig();
			}).dimensions(cx, sy, w, h).build());

			this.addDrawableChild(ButtonWidget.builder(getTopHpText(), b -> {
				topHpEnabled = !topHpEnabled;
				b.setMessage(getTopHpText());
				saveConfig();
			}).dimensions(cx, sy + 19, w, h).build());

			this.addDrawableChild(ButtonWidget.builder(getColorText(), b -> {
				hudTheme = (hudTheme + 1) % 4;
				b.setMessage(getColorText());
				saveConfig();
			}).dimensions(cx, sy + 38, w, h).build());

			this.addDrawableChild(ButtonWidget.builder(getKillEffectText(), b -> {
				killEffectMode = (killEffectMode + 1) % 4;
				b.setMessage(getKillEffectText());
				saveConfig();
			}).dimensions(cx, sy + 57, w, h).build());

			this.addDrawableChild(ButtonWidget.builder(getCritSoundText(), b -> {
				critSoundMode = (critSoundMode + 1) % 4;
				b.setMessage(getCritSoundText());
				saveConfig();
			}).dimensions(cx, sy + 76, w, h).build());

			this.addDrawableChild(ButtonWidget.builder(getHitMarkerText(), b -> {
				hitMarkerEnabled = !hitMarkerEnabled;
				b.setMessage(getHitMarkerText());
				saveConfig();
			}).dimensions(cx, sy + 95, w, h).build());

			this.addDrawableChild(ButtonWidget.builder(getParticlesText(), b -> {
				hitParticlesEnabled = !hitParticlesEnabled;
				b.setMessage(getParticlesText());
				saveConfig();
			}).dimensions(cx, sy + 114, w, h).build());

			this.addDrawableChild(ButtonWidget.builder(getStyleText(), b -> {
				particleStyle = (particleStyle + 1) % 3;
				b.setMessage(getStyleText());
				saveConfig();
			}).dimensions(cx, sy + 133, w, h).build());

			this.addDrawableChild(ButtonWidget.builder(getSkyText(), b -> {
				skyMode = (skyMode + 1) % 4;
				b.setMessage(getSkyText());
				saveConfig();
			}).dimensions(cx, sy + 152, w, h).build());

			this.addDrawableChild(ButtonWidget.builder(getFpsText(), b -> {
				fpsBoostEnabled = !fpsBoostEnabled;
				b.setMessage(getFpsText());
				saveConfig();
			}).dimensions(cx, sy + 171, w, h).build());

			this.addDrawableChild(ButtonWidget.builder(getHurtCamText(), b -> {
				noHurtCamEnabled = !noHurtCamEnabled;
				b.setMessage(getHurtCamText());
				saveConfig();
			}).dimensions(cx, sy + 190, w, h).build());

			this.addDrawableChild(ButtonWidget.builder(Text.literal("Закрыть"), b -> this.close())
					.dimensions(this.width / 2 - 50, sy + 212, 100, 17).build());
		}

		private Text getTargetText() {
			return Text.literal("Target HUD: " + (targetHudEnabled ? "ВКЛ" : "ВЫКЛ"));
		}

		private Text getTopHpText() {
			return Text.literal("Моё HP сверху: " + (topHpEnabled ? "ВКЛ" : "ВЫКЛ"));
		}

		private Text getColorText() {
			String s = switch (hudTheme) {
				case 1 -> "Голубой";
				case 2 -> "Малиновый";
				case 3 -> "Золотой";
				default -> "Фиолетовый";
			};
			return Text.literal("Цвет HUD: " + s);
		}

		private Text getKillEffectText() {
			String s = switch (killEffectMode) {
				case 1 -> "Молот Тора";
				case 2 -> "Золотое копьё";
				case 3 -> "Неон-салют";
				default -> "ВЫКЛ";
			};
			return Text.literal("Килл-эффект: " + s);
		}

		private Text getCritSoundText() {
			String s = switch (critSoundMode) {
				case 1 -> "Колокольчик";
				case 2 -> "Аметист";
				case 3 -> "Опыт (Orb)";
				default -> "Стандарт";
			};
			return Text.literal("Звук крита: " + s);
		}

		private Text getHitMarkerText() {
			return Text.literal("Хитмаркер прицела: " + (hitMarkerEnabled ? "ВКЛ" : "ВЫКЛ"));
		}

		private Text getParticlesText() {
			return Text.literal("Партиклы удара: " + (hitParticlesEnabled ? "ВКЛ" : "ВЫКЛ"));
		}

		private Text getStyleText() {
			String s = switch (particleStyle) {
				case 1 -> "Магия";
				case 2 -> "Сердечки";
				default -> "Звёзды";
			};
			return Text.literal("Вид партиклов: " + s);
		}

		private Text getSkyText() {
			String s = switch (skyMode) {
				case 1 -> "Закат";
				case 2 -> "Ночь";
				case 3 -> "День";
				default -> "Сервер";
			};
			return Text.literal("Приятное небо: " + s);
		}

		private Text getFpsText() {
		return Text.literal("FPS Boost (без облаков): " + (fpsBoostEnabled ? "ВКЛ" : "ВЫКЛ"));
	}

	private Text getHurtCamText() {
		return Text.literal("Без тряски камеры: " + (noHurtCamEnabled ? "ВКЛ" : "ВЫКЛ"));
	}

	@Override
	public void render(DrawContext context, int mouseX, int mouseY, float delta) {
		int cx = this.width / 2 - 122;
		int cy = this.height / 2 - 130;
		int accent = getAccentColor();

		context.fill(cx, cy, cx + 244, cy + 365, 0xDD101018);
		context.fill(cx, cy, cx + 244, cy + 2, accent);
		context.drawCenteredTextWithShadow(this.textRenderer, "ROST VISUALS // 1.21.11", this.width / 2, cy + 7, getSecondaryTextColor());
		super.render(context, mouseX, mouseY, delta);
	}

	@Override
	public boolean shouldPause() {
		return false;
	}
}
}
