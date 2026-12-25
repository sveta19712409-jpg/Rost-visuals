package com.rost.visuals;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudElementRegistry;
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

	// Анимация килл-эффекта (Молот Тора / Золотое копьё)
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
					// МОЛОТ ТОРА: падение молота с неба, пронзание молнией и постепенное испарение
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
					// ЗОЛОТОЕ КОПЬЁ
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
