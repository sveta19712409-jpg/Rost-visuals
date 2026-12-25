package com.rost.visuals;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.BarrelBlock;
import net.minecraft.block.BlockState;
import net.minecraft.block.ChestBlock;
import net.minecraft.block.EnderChestBlock;
import net.minecraft.block.ShulkerBoxBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LightningEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.particle.SimpleParticleType;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;

import java.awt.Color;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.function.Supplier;

public class RostVisualsClient implements ClientModInitializer {
	// Бой (Combat FX)
	public static boolean killEffectEnabled = false;
	public static int killEffectMode = 1;      // 1 = Молот Тора, 2 = Золотое копьё, 3 = Неон-взрыв
	public static boolean hitAuraEnabled = false;
	public static int hitAuraMode = 0;         // 0 = В цвет GUI, 1 = Жёлтый, 2 = Радуга, 3 = Чёрный
	public static boolean hitParticlesEnabled = false;
	public static int particleStyle = 0;       // 0 = Звёзды, 1 = Магия, 2 = Сердечки
	public static boolean critSoundEnabled = false;
	public static int critSoundMode = 1;       // 1 = Колокольчик, 2 = Аметист, 3 = Опыт
	public static boolean hitMarkerEnabled = false;

	// Визуал (Visuals)
	public static boolean chinaHatEnabled = false;
	public static int chinaHatMode = 0;        // 0 = В цвет темы, 1 = Радуга
	public static boolean jumpCirclesEnabled = false;
	public static boolean blockGridEnabled = false;
	public static boolean chestFxEnabled = false;
	public static boolean trailsEnabled = false;
	public static boolean fullBrightEnabled = false;
	public static boolean noHurtCamEnabled = false;
	public static boolean fpsBoostEnabled = false;

	// Мир (World)
	public static boolean customSkyEnabled = false;
	public static int skyMode = 1;             // 1 = Закат, 2 = Ночь, 3 = День
	public static boolean noWeatherEnabled = false;
	public static boolean autoSprintEnabled = false;

	// HUD и координаты для перетаскивания пальцем (Drag HUD)
	public static boolean watermarkEnabled = true;
	public static int wmX = 10, wmY = 28;

	public static boolean targetHudEnabled = false;
	public static int thudX = -1, thudY = -1;

	public static boolean potionHudEnabled = false;
	public static int potX = 10, potY = -1;

	public static boolean topHpEnabled = false;
	public static boolean keystrokesEnabled = false;

	// Тема GUI (0 = Фиолетовый, 1 = Голубой, 2 = Малиновый, 3 = Золотой)
	public static int hudTheme = 0;

	public static final Map<Integer, String> keyBindingsMap = new HashMap<>();
	private static final Set<Integer> pressedKeysCache = new HashSet<>();

	private static LivingEntity currentTarget = null;
	private static long lastTargetTime = 0L;
	private static float animatedHealth = 20.0f;
	private static KeyBinding menuKey;

	private static long lastHitMarkerTime = 0L;
	private static boolean wasOnGround = true;

	private static boolean effectActive = false;
	private static int activeEffectType = 0;
	private static double effX, effY, effZ;
	private static int effTicks = 0;

	private static LivingEntity auraTarget = null;
	private static int auraTicks = 0;

	private static double chestFxX, chestFxY, chestFxZ;
	private static int chestFxTicks = 0;

	private static double lastTrailX = Double.NaN, lastTrailY = Double.NaN, lastTrailZ = Double.NaN;

	private static class JumpCircle {
		final double x, y, z;
		int age = 0;
		JumpCircle(double x, double y, double z) {
			this.x = x;
			this.y = y;
			this.z = z;
		}
	}
	private static final List<JumpCircle> jumpCircles = new ArrayList<>();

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
					client.send(() -> client.setScreen(new ModernDockScreen()));
					return 1;
				}))
		);

		UseBlockCallback.EVENT.register((player, world, hand, hitResult) -> {
			if (world.isClient() && chestFxEnabled) {
				BlockPos pos = hitResult.getBlockPos();
				BlockState state = world.getBlockState(pos);
				if (state.getBlock() instanceof ChestBlock
						|| state.getBlock() instanceof EnderChestBlock
						|| state.getBlock() instanceof ShulkerBoxBlock
						|| state.getBlock() instanceof BarrelBlock) {
					chestFxX = pos.getX() + 0.5;
					chestFxY = pos.getY() + 0.85;
					chestFxZ = pos.getZ() + 0.5;
					chestFxTicks = 24;
				}
			}
			return ActionResult.PASS;
		});

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (menuKey.wasPressed()) {
				client.setScreen(new ModernDockScreen());
			}
			if (client.player == null || client.world == null) return;

			if (client.currentScreen == null) {
				long window = client.getWindow().getHandle();
				for (Map.Entry<Integer, String> entry : keyBindingsMap.entrySet()) {
					int key = entry.getKey();
					if (key > 0 && isKeyJustPressed(window, key)) {
						executeBindAction(client, entry.getValue());
					}
				}
			} else {
				pressedKeysCache.clear();
			}

			if (autoSprintEnabled && client.player.input.hasForwardMovement() && !client.player.isSneaking() && !client.player.horizontalCollision) {
				client.player.setSprinting(true);
			}

			if (fullBrightEnabled) {
				client.player.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, 400, 0, false, false, false));
			}

			if (noWeatherEnabled) {
				client.world.setRainGradient(0.0f);
				client.world.setThunderGradient(0.0f);
			}

			// Яркий след при движении (непрозрачный цвет 0xFF000000 | rgb + принудительный рендер)
			if (trailsEnabled) {
				double px = client.player.getX();
				double py = client.player.getY() + 0.15;
				double pz = client.player.getZ();
				if (!Double.isNaN(lastTrailX)) {
					double dist = Math.hypot(px - lastTrailX, pz - lastTrailZ);
					if (dist > 0.02 && dist < 3.0) {
						int steps = Math.max(3, (int) (dist * 10));
						DustParticleEffect trailDust = new DustParticleEffect(0xFF000000 | (getAccentColor() & 0x00FFFFFF), 1.1f);
						for (int s = 0; s <= steps; s++) {
							double t = s / (double) steps;
							double ix = MathHelper.lerp(t, lastTrailX, px);
							double iy = MathHelper.lerp(t, lastTrailY, py);
							double iz = MathHelper.lerp(t, lastTrailZ, pz);
							client.world.addParticleClient(trailDust, true, true, ix, iy, iz, 0, 0.005, 0);
							client.world.addParticleClient(trailDust, true, true, ix, iy + 0.25, iz, 0, 0.005, 0);
						}
					}
				}
				lastTrailX = px;
				lastTrailY = py;
				lastTrailZ = pz;
			} else {
				lastTrailX = Double.NaN;
			}

			// Плотная Китайская шляпа (5 колец + 0xFF000000, видна от 3-го лица F5)
			if (chinaHatEnabled && !client.options.getPerspective().isFirstPerson()) {
				double baseX = client.player.getX();
				double baseY = client.player.getY() + client.player.getHeight() + 0.06;
				double baseZ = client.player.getZ();
				int baseRgb = getAccentColor() & 0x00FFFFFF;

				for (int ring = 0; ring < 5; ring++) {
					double radius = 0.62 - ring * 0.13;
					double ry = baseY + ring * 0.085;
					int points = 28 - ring * 4;
					for (int i = 0; i < points; i++) {
						double angle = (Math.PI * 2.0 * i) / points + (client.player.age * 0.05);
						double px = baseX + Math.cos(angle) * radius;
						double pz = baseZ + Math.sin(angle) * radius;
						int rgb = baseRgb;
						if (chinaHatMode == 1) {
							float hue = (float) (((System.currentTimeMillis() % 2500L) / 2500.0) + (i / (double) Math.max(1, points))) % 1.0f;
							rgb = Color.HSBtoRGB(hue, 0.90f, 1.0f) & 0x00FFFFFF;
						}
						client.world.addParticleClient(new DustParticleEffect(0xFF000000 | rgb, 0.95f), true, true, px, ry, pz, 0, 0, 0);
					}
				}
			}

			if (blockGridEnabled && client.player.age % 2 == 0) {
				int px = MathHelper.floor(client.player.getX());
				int pz = MathHelper.floor(client.player.getZ());
				double py = client.player.getY() + 0.03;
				DustParticleEffect gridDust = new DustParticleEffect(0xFF000000 | (getAccentColor() & 0x00FFFFFF), 0.70f);

				for (int dx = -3; dx <= 3; dx++) {
					for (int dz = -3; dz <= 3; dz++) {
						if (Math.abs(dx) + Math.abs(dz) > 4) continue;
						double bx = px + dx;
						double bz = pz + dz;
						client.world.addParticleClient(gridDust, true, true, bx, py, bz, 0, 0, 0);
						client.world.addParticleClient(gridDust, true, true, bx + 0.5, py, bz, 0, 0, 0);
						client.world.addParticleClient(gridDust, true, true, bx, py, bz + 0.5, 0, 0, 0);
					}
				}
			}

			if (chestFxTicks > 0) {
				chestFxTicks--;
				double progress = (24 - chestFxTicks) / 24.0;
				DustParticleEffect emeraldGlow = new DustParticleEffect(0xFF2EFF7A, 1.1f);
				DustParticleEffect goldGlow = new DustParticleEffect(0xFFFFD147, 1.0f);

				double spiralY = chestFxY + progress * 1.1;
				for (int i = 0; i < 4; i++) {
					double ang = progress * Math.PI * 4.0 + (Math.PI * 0.5 * i);
					double rad = 0.65 * (1.0 - progress * 0.4);
					client.world.addParticleClient(i % 2 == 0 ? emeraldGlow : goldGlow, true, true,
							chestFxX + Math.cos(ang) * rad, spiralY, chestFxZ + Math.sin(ang) * rad, 0, 0.03, 0);
				}
			}

			boolean onGround = client.player.isOnGround();
			if (jumpCirclesEnabled && wasOnGround && !onGround && client.player.getVelocity().y > 0.05) {
				jumpCircles.add(new JumpCircle(client.player.getX(), client.player.getY() + 0.04, client.player.getZ()));
			}
			wasOnGround = onGround;

			if (!jumpCircles.isEmpty()) {
				DustParticleEffect circleDust = new DustParticleEffect(0xFF000000 | (getAccentColor() & 0x00FFFFFF), 0.95f);
				Iterator<JumpCircle> it = jumpCircles.iterator();
				while (it.hasNext()) {
					JumpCircle jc = it.next();
					jc.age++;
					double radius = 0.35 + jc.age * 0.11;
					for (int i = 0; i < 24; i++) {
						double a = (Math.PI * 2.0 * i) / 24.0;
						client.world.addParticleClient(circleDust, true, true, jc.x + Math.cos(a) * radius, jc.y, jc.z + Math.sin(a) * radius, 0, 0, 0);
					}
					if (jc.age >= 12) it.remove();
				}
			}

			if (auraTarget != null && auraTicks > 0) {
				auraTicks--;
				if (auraTarget.isAlive()) {
					double tx = auraTarget.getX();
					double ty = auraTarget.getY() + 0.2 + (8 - auraTicks) * 0.22;
					double tz = auraTarget.getZ();
					double r = 0.75 + Math.sin((8 - auraTicks) * 0.4) * 0.25;

					for (int i = 0; i < 18; i++) {
						double ang = (Math.PI * 2.0 * i) / 18.0 + auraTicks * 0.45;
						double px = tx + Math.cos(ang) * r;
						double pz = tz + Math.sin(ang) * r;

						int rgb = switch (hitAuraMode) {
							case 1 -> (i % 2 == 0) ? 0xFFE600 : 0xFFFF88;
							case 2 -> Color.HSBtoRGB((float) (((System.currentTimeMillis() % 2000L) / 2000.0) + (i / 18.0)) % 1.0f, 0.95f, 1.0f) & 0x00FFFFFF;
							case 3 -> (i % 2 == 0) ? 0x111116 : 0x2A2A35;
							default -> (i % 2 == 0) ? 0xFFFFFF : (getAccentColor() & 0x00FFFFFF);
						};

						client.world.addParticleClient(new DustParticleEffect(0xFF000000 | rgb, 1.2f), true, true, px, ty, pz, 0, 0.03, 0);
					}
				} else {
					auraTarget = null;
				}
			}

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
									client.world.addParticleClient(ParticleTypes.END_ROD, true, true, effX + dx, hammerY + dy, effZ + dz, 0, -0.2, 0);
								}
							}
						}
						for (double hy = 0.7; hy <= 1.8; hy += 0.25) {
							client.world.addParticleClient(ParticleTypes.ELECTRIC_SPARK, true, true, effX, hammerY + hy, effZ, 0, -0.2, 0);
						}
					} else {
						if (effTicks == 6) {
							LightningEntity lightning = new LightningEntity(EntityType.LIGHTNING_BOLT, client.world);
							lightning.refreshPositionAfterTeleport(effX, effY, effZ);
							lightning.setCosmetic(true);
							client.world.addEntity(lightning);
							for (int a = 0; a < 24; a++) {
								double angle = (Math.PI * 2.0 * a) / 24.0;
								client.world.addParticleClient(ParticleTypes.ELECTRIC_SPARK, true, true, effX, effY + 0.2, effZ,
										Math.cos(angle) * 0.45, 0.05, Math.sin(angle) * 0.45);
							}
						}
						for (int i = 0; i < 9; i++) {
							double ox = (client.world.random.nextDouble() - 0.5) * 0.9;
							double oz = (client.world.random.nextDouble() - 0.5) * 0.9;
							double oy = client.world.random.nextDouble() * 1.8;
							client.world.addParticleClient(ParticleTypes.SOUL_FIRE_FLAME, true, true, effX + ox, effY + oy, effZ + oz, 0, 0.14, 0);
							client.world.addParticleClient(ParticleTypes.ELECTRIC_SPARK, true, true, effX + ox, effY + oy, effZ + oz, 0, 0.22, 0);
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
							client.world.addParticleClient(ParticleTypes.WAX_ON, true, true, px, py, pz, 0, 0, 0);
						}
					} else {
						for (int i = 0; i < 8; i++) {
							double ox = (client.world.random.nextDouble() - 0.5) * 1.0;
							double oz = (client.world.random.nextDouble() - 0.5) * 1.0;
							client.world.addParticleClient(ParticleTypes.WAX_ON, true, true, effX + ox, effY + 0.8, effZ + oz, 0, 0.16, 0);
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
				long now = System.currentTimeMillis();
				currentTarget = living;
				lastTargetTime = now;
				lastHitMarkerTime = now;

				if (hitAuraEnabled) {
					auraTarget = living;
					auraTicks = 8;
				}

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
					float pitch = (critSoundMode == 1) ? 1.55f : 1.25f;
					player.playSound(sound, 1.0f, pitch);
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
						world.addParticleClient(type, true, true, living.getX(), living.getY() + living.getHeight() * 0.6, living.getZ(), vx, vy, vz);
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
	private static boolean isKeyJustPressed(long window, int keyCode) {
		boolean down = GLFW.glfwGetKey(window, keyCode) == GLFW.GLFW_PRESS;
		if (down) {
			return pressedKeysCache.add(keyCode);
		} else {
			pressedKeysCache.remove(keyCode);
			return false;
		}
	}

	private static void executeBindAction(MinecraftClient client, String action) {
		if (action == null || action.isEmpty()) return;
		if (action.startsWith("CMD:")) {
			String raw = action.substring(4).trim();
			if (client.player != null && client.player.networkHandler != null && !raw.isEmpty()) {
				if (raw.startsWith("/")) client.player.networkHandler.sendChatCommand(raw.substring(1));
				else client.player.networkHandler.sendChatMessage(raw);
			}
		} else if (action.startsWith("MOD:")) {
			toggleModuleByName(action.substring(4));
			saveConfig();
		} else if (action.startsWith("SWAP:")) {
			int mode = action.equals("SWAP:1") ? 1 : 0;
			performQuickSwap(client, mode);
		}
	}

	private static void performQuickSwap(MinecraftClient client, int mode) {
		if (client.player == null) return;
		PlayerInventory inv = client.player.getInventory();
		int current = inv.getSelectedSlot();
		ItemStack held = inv.getStack(current);

		if (mode == 0) {
			int maceSlot = findHotbarSlot(inv, stack -> stack.isOf(Items.MACE));
			int swordSlot = findHotbarSlot(inv, stack -> stack.isIn(ItemTags.SWORDS));
			if (held.isOf(Items.MACE) && swordSlot != -1) inv.setSelectedSlot(swordSlot);
			else if (maceSlot != -1 && current != maceSlot) inv.setSelectedSlot(maceSlot);
			else if (swordSlot != -1) inv.setSelectedSlot(swordSlot);
		} else {
			int spearSlot = findHotbarSlot(inv, stack -> stack.isOf(Items.TRIDENT) || stack.getItem().toString().contains("spear"));
			int emptySlot = findHotbarSlot(inv, ItemStack::isEmpty);
			if ((held.isOf(Items.TRIDENT) || held.getItem().toString().contains("spear")) && emptySlot != -1) inv.setSelectedSlot(emptySlot);
			else if (spearSlot != -1 && current != spearSlot) inv.setSelectedSlot(spearSlot);
			else if (emptySlot != -1) inv.setSelectedSlot(emptySlot);
		}
	}

	private static int findHotbarSlot(PlayerInventory inv, java.util.function.Predicate<ItemStack> filter) {
		for (int i = 0; i < 9; i++) {
			if (filter.test(inv.getStack(i))) return i;
		}
		return -1;
	}

	private static void toggleModuleByName(String name) {
		switch (name) {
			case "Kill Effect" -> killEffectEnabled = !killEffectEnabled;
			case "Hit Aura" -> hitAuraEnabled = !hitAuraEnabled;
			case "Hit Particles" -> hitParticlesEnabled = !hitParticlesEnabled;
			case "Crit Sound" -> critSoundEnabled = !critSoundEnabled;
			case "Hit Marker" -> hitMarkerEnabled = !hitMarkerEnabled;
			case "China Hat" -> chinaHatEnabled = !chinaHatEnabled;
			case "Jump Circles" -> jumpCirclesEnabled = !jumpCirclesEnabled;
			case "Block Grid" -> blockGridEnabled = !blockGridEnabled;
			case "Chest Aura" -> chestFxEnabled = !chestFxEnabled;
			case "Player Trails" -> trailsEnabled = !trailsEnabled;
			case "Full Bright" -> fullBrightEnabled = !fullBrightEnabled;
			case "No Hurt Cam" -> noHurtCamEnabled = !noHurtCamEnabled;
			case "FPS Boost" -> fpsBoostEnabled = !fpsBoostEnabled;
			case "Custom Sky" -> customSkyEnabled = !customSkyEnabled;
			case "No Weather" -> noWeatherEnabled = !noWeatherEnabled;
			case "Auto Sprint" -> autoSprintEnabled = !autoSprintEnabled;
			case "Rostvisual" -> watermarkEnabled = !watermarkEnabled;
			case "Potion HUD" -> potionHudEnabled = !potionHudEnabled;
			case "Target HUD" -> targetHudEnabled = !targetHudEnabled;
			case "Top HP" -> topHpEnabled = !topHpEnabled;
			case "Keystrokes" -> keystrokesEnabled = !keystrokesEnabled;
		}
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
				client.player.playSound(SoundEvents.ITEM_TRIDENT_THUNDER.value(), 1.0f, 1.15f);
			}
		} else if (killEffectMode == 3) {
			for (int i = 0; i < 35; i++) {
				double vx = (world.random.nextDouble() - 0.5) * 0.7;
				double vy = world.random.nextDouble() * 0.65 + 0.1;
				double vz = (world.random.nextDouble() - 0.5) * 0.7;
				world.addParticleClient(ParticleTypes.END_ROD, true, true, x, y + 1.0, z, vx, vy, vz);
			}
			if (client.player != null) {
				client.player.playSound(SoundEvents.ENTITY_FIREWORK_ROCKET_BLAST, 1.0f, 1.2f);
			}
		}
	}

	public static int getAccentColor() {
		return switch (hudTheme) {
			case 1 -> 0xFF00D4FF;
			case 2 -> 0xFFFF2E63;
			case 3 -> 0xFFFFC93C;
			default -> 0xFF8B5CF6;
		};
	}

	public static int getAccentSoftColor() {
		return switch (hudTheme) {
			case 1 -> 0x3800D4FF;
			case 2 -> 0x38FF2E63;
			case 3 -> 0x38FFC93C;
			default -> 0x388B5CF6;
		};
	}

	public static int getSecondaryTextColor() {
		return switch (hudTheme) {
			case 1 -> 0xFF9BE8FF;
			case 2 -> 0xFFFFA6BD;
			case 3 -> 0xFFFFE9A6;
			default -> 0xFFD8B4FE;
		};
	}

	public static void drawRoundedRect(DrawContext ctx, int x, int y, int w, int h, int r, int color) {
		if (w <= 0 || h <= 0) return;
		r = Math.min(r, Math.min(w / 2, h / 2));
		ctx.fill(x + r, y, x + w - r, y + h, color);
		ctx.fill(x, y + r, x + r, y + h - r, color);
		ctx.fill(x + w - r, y + r, x + w, y + h - r, color);
		for (int dy = 0; dy < r; dy++) {
			int dx = (int) Math.round(r - Math.sqrt(r * r - (r - dy - 0.5) * (r - dy - 0.5)));
			ctx.fill(x + dx, y + dy, x + r, y + dy + 1, color);
			ctx.fill(x + w - r, y + dy, x + w - dx, y + dy + 1, color);
			ctx.fill(x + dx, y + h - dy - 1, x + r, y + h - dy, color);
			ctx.fill(x + w - r, y + h - dy - 1, x + w - dx, y + h - dy, color);
		}
	}

	private void renderHud(DrawContext context, RenderTickCounter tickCounter) {
		MinecraftClient client = MinecraftClient.getInstance();
		if (client.player == null || client.options.hudHidden) return;

		int sw = client.getWindow().getScaledWidth();
		int sh = client.getWindow().getScaledHeight();
		int accent = getAccentColor();
		long now = System.currentTimeMillis();

		if (watermarkEnabled) {
			String brand = "Rostvisual";
			int bh = 18;
			int bw = client.textRenderer.getWidth(brand) + 24;
			int radius = bh / 2;

			drawRoundedRect(context, wmX - 1, wmY - 1, bw + 2, bh + 2, radius + 1, accent);
			drawRoundedRect(context, wmX, wmY, bw, bh, radius, 0xE6121117);
			drawRoundedRect(context, wmX + 6, wmY + 6, 6, 6, 3, accent);
			context.drawText(client.textRenderer, brand, wmX + 16, wmY + 5, 0xFFFFFFFF, false);
		}

		if (hitMarkerEnabled && now - lastHitMarkerTime < 180L) {
			int cx = sw / 2;
			int cy = sh / 2;
			for (int i = 3; i <= 7; i++) {
				context.fill(cx - i, cy - i, cx - i + 1, cy - i + 1, accent);
				context.fill(cx + i, cy - i, cx + i + 1, cy - i + 1, accent);
				context.fill(cx - i, cy + i, cx - i + 1, cy + i + 1, accent);
				context.fill(cx + i, cy + i, cx + i + 1, cy + i + 1, accent);
			}
		}

		if (potionHudEnabled) {
			Collection<StatusEffectInstance> effects = client.player.getStatusEffects();
			if (!effects.isEmpty()) {
				int px = potX;
				int py = (potY >= 0) ? potY : (sh / 2 - (effects.size() * 13) / 2);
				int pw = 114;
				int ph = 16 + effects.size() * 12;

				drawRoundedRect(context, px, py, pw, ph, 6, 0xCC121117);
				context.drawText(client.textRenderer, "Зелья", px + 6, py + 4, getSecondaryTextColor(), false);

				int rowY = py + 15;
				for (StatusEffectInstance eff : effects) {
					String name = eff.getEffectType().value().getName().getString();
					int amp = eff.getAmplifier();
					if (amp == 1) name += " II";
					else if (amp == 2) name += " III";
					else if (amp >= 3) name += " " + (amp + 1);

					int totalSec = eff.getDuration() / 20;
					String timeStr = eff.isInfinite() ? "∞" : String.format("%d:%02d", totalSec / 60, totalSec % 60);

					int tw = client.textRenderer.getWidth(timeStr);
					int maxNameW = pw - tw - 14;
					while (name.length() > 3 && client.textRenderer.getWidth(name) > maxNameW) {
						name = name.substring(0, name.length() - 1);
					}

					int timeColor = (!eff.isInfinite() && totalSec <= 10) ? 0xFFFF4D6D : 0xFFEAEAF2;
					context.drawText(client.textRenderer, name, px + 6, rowY, 0xFFD0CFD8, false);
					context.drawText(client.textRenderer, timeStr, px + pw - 6 - tw, rowY, timeColor, false);
					rowY += 12;
				}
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
			int by = 24;

			drawRoundedRect(context, bx, by, bw, 15, 7, 0xCC121117);
			int textColor = myHp <= 6.0f ? 0xFFFF4D6D : getSecondaryTextColor();
			context.drawCenteredTextWithShadow(client.textRenderer, hpStr, sw / 2, by + 3, textColor);
		}

		if (keystrokesEnabled) {
			int kx = 12;
			int ky = wmY + 24;
			drawKeyBox(context, client, "W", kx + 22, ky, client.options.forwardKey.isPressed(), accent);
			drawKeyBox(context, client, "A", kx, ky + 22, client.options.leftKey.isPressed(), accent);
			drawKeyBox(context, client, "S", kx + 22, ky + 22, client.options.backKey.isPressed(), accent);
			drawKeyBox(context, client, "D", kx + 44, ky + 22, client.options.rightKey.isPressed(), accent);
		}

		if (!targetHudEnabled || currentTarget == null) return;
		LivingEntity target = currentTarget;

		int x = (thudX >= 0) ? thudX : (sw / 2 + 16);
		int y = (thudY >= 0) ? thudY : (sh / 2 + 34);
		int width = 132;
		int height = 34;

		drawRoundedRect(context, x - 1, y - 1, width + 2, height + 2, 8, accent);
		drawRoundedRect(context, x, y, width, height, 7, 0xD9121117);

		int headSize = 24;
		int hx = x + 5;
		int hy = y + 5;
		if (target instanceof AbstractClientPlayerEntity playerTarget) {
			PlayerSkinDrawer.draw(context, playerTarget.getSkin(), hx, hy, headSize);
		} else {
			drawRoundedRect(context, hx, hy, headSize, headSize, 4, getAccentSoftColor());
			String letter = target.getName().getString().isEmpty() ? "?" : target.getName().getString().substring(0, 1).toUpperCase(Locale.ROOT);
			context.drawCenteredTextWithShadow(client.textRenderer, letter, hx + headSize / 2, hy + 8, 0xFFFFFFFF);
		}

		String name = target.getName().getString();
		if (name.length() > 12) name = name.substring(0, 12);
		context.drawText(client.textRenderer, name, hx + headSize + 6, y + 6, 0xFFFFFFFF, false);

		float hp = Math.max(0.0f, target.getHealth());
		float maxHp = Math.max(1.0f, target.getMaxHealth());
		animatedHealth = MathHelper.lerp(0.15f, animatedHealth, Math.min(hp, maxHp));

		String hpText = String.format("%.1f", hp);
		int hpw = client.textRenderer.getWidth(hpText);
		context.drawText(client.textRenderer, hpText, x + width - 6 - hpw, y + 6, getSecondaryTextColor(), false);

		int barX = hx + headSize + 6;
		int barY = y + 21;
		int barW = width - headSize - 17;
		int filledW = (int) (barW * MathHelper.clamp(animatedHealth / maxHp, 0.0f, 1.0f));

		drawRoundedRect(context, barX, barY, barW, 5, 2, 0xFF221F30);
		int barColor = (hp / maxHp) > 0.30f ? accent : 0xFFFF4D6D;
		drawRoundedRect(context, barX, barY, filledW, 5, 2, barColor);
	}

	private void drawKeyBox(DrawContext context, MinecraftClient client, String label, int x, int y, boolean pressed, int accent) {
		drawRoundedRect(context, x, y, 20, 20, 5, pressed ? accent : 0xB8121117);
		int tw = client.textRenderer.getWidth(label);
		context.drawText(client.textRenderer, label, x + (20 - tw) / 2, y + 6, pressed ? 0xFFFFFFFF : 0xFFB0AFBE, false);
	}

	public static void saveConfig() {
		try {
			Path path = FabricLoader.getInstance().getConfigDir().resolve("rostvisuals.properties");
			Properties props = new Properties();
			props.setProperty("watermarkEnabled", String.valueOf(watermarkEnabled));
			props.setProperty("wmX", String.valueOf(wmX));
			props.setProperty("wmY", String.valueOf(wmY));
			props.setProperty("thudX", String.valueOf(thudX));
			props.setProperty("thudY", String.valueOf(thudY));
			props.setProperty("potX", String.valueOf(potX));
			props.setProperty("potY", String.valueOf(potY));
			props.setProperty("killEffectEnabled", String.valueOf(killEffectEnabled));
			props.setProperty("killEffectMode", String.valueOf(killEffectMode));
			props.setProperty("hitAuraEnabled", String.valueOf(hitAuraEnabled));
			props.setProperty("hitAuraMode", String.valueOf(hitAuraMode));
			props.setProperty("hitParticlesEnabled", String.valueOf(hitParticlesEnabled));
			props.setProperty("particleStyle", String.valueOf(particleStyle));
			props.setProperty("critSoundEnabled", String.valueOf(critSoundEnabled));
			props.setProperty("critSoundMode", String.valueOf(critSoundMode));
			props.setProperty("hitMarkerEnabled", String.valueOf(hitMarkerEnabled));
			props.setProperty("chinaHatEnabled", String.valueOf(chinaHatEnabled));
			props.setProperty("chinaHatMode", String.valueOf(chinaHatMode));
			props.setProperty("jumpCirclesEnabled", String.valueOf(jumpCirclesEnabled));
			props.setProperty("blockGridEnabled", String.valueOf(blockGridEnabled));
			props.setProperty("chestFxEnabled", String.valueOf(chestFxEnabled));
			props.setProperty("trailsEnabled", String.valueOf(trailsEnabled));
			props.setProperty("fullBrightEnabled", String.valueOf(fullBrightEnabled));
			props.setProperty("customSkyEnabled", String.valueOf(customSkyEnabled));
			props.setProperty("skyMode", String.valueOf(skyMode));
			props.setProperty("noWeatherEnabled", String.valueOf(noWeatherEnabled));
			props.setProperty("targetHudEnabled", String.valueOf(targetHudEnabled));
			props.setProperty("potionHudEnabled", String.valueOf(potionHudEnabled));
			props.setProperty("topHpEnabled", String.valueOf(topHpEnabled));
			props.setProperty("keystrokesEnabled", String.valueOf(keystrokesEnabled));
			props.setProperty("noHurtCamEnabled", String.valueOf(noHurtCamEnabled));
			props.setProperty("fpsBoostEnabled", String.valueOf(fpsBoostEnabled));
			props.setProperty("autoSprintEnabled", String.valueOf(autoSprintEnabled));
			props.setProperty("hudTheme", String.valueOf(hudTheme));

			StringBuilder sb = new StringBuilder();
			for (Map.Entry<Integer, String> e : keyBindingsMap.entrySet()) {
				if (e.getKey() > 0 && e.getValue() != null && !e.getValue().isEmpty()) {
					if (!sb.isEmpty()) sb.append(";;");
					sb.append(e.getKey()).append("=>").append(e.getValue());
				}
			}
			props.setProperty("keyBindingsMap", sb.toString());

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
			watermarkEnabled = Boolean.parseBoolean(props.getProperty("watermarkEnabled", "true"));
			wmX = Integer.parseInt(props.getProperty("wmX", "10"));
			wmY = Integer.parseInt(props.getProperty("wmY", "28"));
			thudX = Integer.parseInt(props.getProperty("thudX", "-1"));
			thudY = Integer.parseInt(props.getProperty("thudY", "-1"));
			potX = Integer.parseInt(props.getProperty("potX", "10"));
			potY = Integer.parseInt(props.getProperty("potY", "-1"));
			killEffectEnabled = Boolean.parseBoolean(props.getProperty("killEffectEnabled", "false"));
			killEffectMode = Integer.parseInt(props.getProperty("killEffectMode", "1"));
			hitAuraEnabled = Boolean.parseBoolean(props.getProperty("hitAuraEnabled", "false"));
			hitAuraMode = Integer.parseInt(props.getProperty("hitAuraMode", "0"));
			hitParticlesEnabled = Boolean.parseBoolean(props.getProperty("hitParticlesEnabled", "false"));
			particleStyle = Integer.parseInt(props.getProperty("particleStyle", "0"));
			critSoundEnabled = Boolean.parseBoolean(props.getProperty("critSoundEnabled", "false"));
			critSoundMode = Integer.parseInt(props.getProperty("critSoundMode", "1"));
			hitMarkerEnabled = Boolean.parseBoolean(props.getProperty("hitMarkerEnabled", "false"));
			chinaHatEnabled = Boolean.parseBoolean(props.getProperty("chinaHatEnabled", "false"));
			chinaHatMode = Integer.parseInt(props.getProperty("chinaHatMode", "0"));
			jumpCirclesEnabled = Boolean.parseBoolean(props.getProperty("jumpCirclesEnabled", "false"));
			blockGridEnabled = Boolean.parseBoolean(props.getProperty("blockGridEnabled", "false"));
			chestFxEnabled = Boolean.parseBoolean(props.getProperty("chestFxEnabled", "false"));
			trailsEnabled = Boolean.parseBoolean(props.getProperty("trailsEnabled", "false"));
			fullBrightEnabled = Boolean.parseBoolean(props.getProperty("fullBrightEnabled", "false"));
			customSkyEnabled = Boolean.parseBoolean(props.getProperty("customSkyEnabled", "false"));
			skyMode = Integer.parseInt(props.getProperty("skyMode", "1"));
			noWeatherEnabled = Boolean.parseBoolean(props.getProperty("noWeatherEnabled", "false"));
			targetHudEnabled = Boolean.parseBoolean(props.getProperty("targetHudEnabled", "false"));
			potionHudEnabled = Boolean.parseBoolean(props.getProperty("potionHudEnabled", "false"));
			topHpEnabled = Boolean.parseBoolean(props.getProperty("topHpEnabled", "false"));
			keystrokesEnabled = Boolean.parseBoolean(props.getProperty("keystrokesEnabled", "false"));
			noHurtCamEnabled = Boolean.parseBoolean(props.getProperty("noHurtCamEnabled", "false"));
			fpsBoostEnabled = Boolean.parseBoolean(props.getProperty("fpsBoostEnabled", "false"));
			autoSprintEnabled = Boolean.parseBoolean(props.getProperty("autoSprintEnabled", "false"));
			hudTheme = Integer.parseInt(props.getProperty("hudTheme", "0"));

			keyBindingsMap.clear();
			String mapStr = props.getProperty("keyBindingsMap", "");
			if (!mapStr.isEmpty()) {
				for (String item : mapStr.split(";;")) {
					String[] kv = item.split("=>", 2);
					if (kv.length == 2) {
						keyBindingsMap.put(Integer.parseInt(kv[0]), kv[1]);
					}
				}
			}
		} catch (Exception ignored) {
		}
	}
	public static class WasterStyleScreen extends Screen {
		private record ModuleCard(String name, String desc, Supplier<String> mode, Supplier<Boolean> enabled, Runnable toggle, Runnable cycle) {}
		private int topTab = 0; // 0 = Visuals, 1 = HUD, 2 = Utilities, 3 = Binds, 4 = Theme
		private int page = 0;
		private boolean searching = false;
		private String searchQuery = "";

		private int selectedKeyCode = GLFW.GLFW_KEY_V;
		private int actionType = 0; // 0 = Команда, 1 = Модуль, 2 = Свап
		private String cmdInput = "/home";
		private int moduleIndex = 0;
		private int swapIndex = 0;
		private boolean typingCommand = false;
		private int draggingHud = 0;

		private static final List<String> ALL_MODULES = List.of(
				"China Hat", "Hit Aura", "Kill Effect", "Block Grid", "Chest Aura",
				"Hit Particles", "Crit Sound", "Hit Marker", "Jump Circles",
				"Player Trails", "Full Bright", "No Hurt Cam", "FPS Boost", "Custom Sky",
				"No Weather", "Auto Sprint", "Target HUD", "Potion HUD", "Top HP", "Keystrokes"
		);

		private static final List<List<String>> KB_LABELS = List.of(
				List.of("Esc", "F1", "F2", "F3", "F4", "F5", "F6", "F7", "F8", "F9", "F10", "F11", "F12"),
				List.of("~", "1", "2", "3", "4", "5", "6", "7", "8", "9", "0", "-", "+"),
				List.of("Tab", "Q", "W", "E", "R", "T", "Y", "U", "I", "O", "P", "LBr", "RBr", "BSl"),
				List.of("Caps", "A", "S", "D", "F", "G", "H", "J", "K", "L", ";", "'"),
				List.of("Shift", "Z", "X", "C", "V", "B", "N", "M", ",", ".", "/"),
				List.of("Ctrl", "Alt", "Space")
		);

		private static final List<List<Integer>> KB_CODES = List.of(
				List.of(GLFW.GLFW_KEY_ESCAPE, GLFW.GLFW_KEY_F1, GLFW.GLFW_KEY_F2, GLFW.GLFW_KEY_F3, GLFW.GLFW_KEY_F4, GLFW.GLFW_KEY_F5, GLFW.GLFW_KEY_F6, GLFW.GLFW_KEY_F7, GLFW.GLFW_KEY_F8, GLFW.GLFW_KEY_F9, GLFW.GLFW_KEY_F10, GLFW.GLFW_KEY_F11, GLFW.GLFW_KEY_F12),
				List.of(GLFW.GLFW_KEY_GRAVE_ACCENT, GLFW.GLFW_KEY_1, GLFW.GLFW_KEY_2, GLFW.GLFW_KEY_3, GLFW.GLFW_KEY_4, GLFW.GLFW_KEY_5, GLFW.GLFW_KEY_6, GLFW.GLFW_KEY_7, GLFW.GLFW_KEY_8, GLFW.GLFW_KEY_9, GLFW.GLFW_KEY_0, GLFW.GLFW_KEY_MINUS, GLFW.GLFW_KEY_EQUAL),
				List.of(GLFW.GLFW_KEY_TAB, GLFW.GLFW_KEY_Q, GLFW.GLFW_KEY_W, GLFW.GLFW_KEY_E, GLFW.GLFW_KEY_R, GLFW.GLFW_KEY_T, GLFW.GLFW_KEY_Y, GLFW.GLFW_KEY_U, GLFW.GLFW_KEY_I, GLFW.GLFW_KEY_O, GLFW.GLFW_KEY_P, GLFW.GLFW_KEY_LEFT_BRACKET, GLFW.GLFW_KEY_RIGHT_BRACKET, GLFW.GLFW_KEY_BACKSLASH),
				List.of(GLFW.GLFW_KEY_CAPS_LOCK, GLFW.GLFW_KEY_A, GLFW.GLFW_KEY_S, GLFW.GLFW_KEY_D, GLFW.GLFW_KEY_F, GLFW.GLFW_KEY_G, GLFW.GLFW_KEY_H, GLFW.GLFW_KEY_J, GLFW.GLFW_KEY_K, GLFW.GLFW_KEY_L, GLFW.GLFW_KEY_SEMICOLON, GLFW.GLFW_KEY_APOSTROPHE),
				List.of(GLFW.GLFW_KEY_LEFT_SHIFT, GLFW.GLFW_KEY_Z, GLFW.GLFW_KEY_X, GLFW.GLFW_KEY_C, GLFW.GLFW_KEY_V, GLFW.GLFW_KEY_B, GLFW.GLFW_KEY_N, GLFW.GLFW_KEY_M, GLFW.GLFW_KEY_COMMA, GLFW.GLFW_KEY_PERIOD, GLFW.GLFW_KEY_SLASH),
				List.of(GLFW.GLFW_KEY_LEFT_CONTROL, GLFW.GLFW_KEY_LEFT_ALT, GLFW.GLFW_KEY_SPACE)
		);

		public WasterStyleScreen() {
			super(Text.literal("Rostvisual"));
			syncEditorFromSelectedKey();
		}

		private void syncEditorFromSelectedKey() {
			String existing = keyBindingsMap.get(selectedKeyCode);
			if (existing == null) {
				actionType = 0;
				cmdInput = "/home";
			} else if (existing.startsWith("CMD:")) {
				actionType = 0;
				cmdInput = existing.substring(4);
			} else if (existing.startsWith("MOD:")) {
				actionType = 1;
				String modName = existing.substring(4);
				for (int i = 0; i < ALL_MODULES.size(); i++) {
					if (ALL_MODULES.get(i).equals(modName)) {
						moduleIndex = i;
						break;
					}
				}
			} else if (existing.startsWith("SWAP:")) {
				actionType = 2;
				swapIndex = existing.equals("SWAP:1") ? 1 : 0;
			}
		}

		private String getSelectedKeyLabel() {
			for (int r = 0; r < KB_CODES.size(); r++) {
				for (int c = 0; c < KB_CODES.get(r).size(); c++) {
					if (KB_CODES.get(r).get(c) == selectedKeyCode) return KB_LABELS.get(r).get(c);
				}
			}
			return "V";
		}

		private String formatActionHuman(String raw) {
			if (raw == null || raw.isEmpty()) return "Пусто";
			if (raw.startsWith("CMD:")) return raw.substring(4);
			if (raw.startsWith("MOD:")) return raw.substring(4);
			if (raw.equals("SWAP:1")) return "Копьё+Рука";
			if (raw.equals("SWAP:0")) return "Булава+Меч";
			return raw;
		}

		private List<ModuleCard> getTabCards(int tab) {
			List<ModuleCard> list = new ArrayList<>();
			switch (tab) {
				case 0 -> { // Visuals
					list.add(new ModuleCard("Hit Aura", "Вихрь при ударе", () -> switch (hitAuraMode) {
						case 1 -> "Жёлтый";
						case 2 -> "Радуга";
						case 3 -> "Чёрный";
						default -> "Тема GUI";
					}, () -> hitAuraEnabled, () -> hitAuraEnabled = !hitAuraEnabled, () -> hitAuraMode = (hitAuraMode + 1) % 4));

					list.add(new ModuleCard("China Hat", "Шляпа над головой", () -> chinaHatMode == 1 ? "Радуга" : "Тема GUI",
							() -> chinaHatEnabled, () -> chinaHatEnabled = !chinaHatEnabled, () -> chinaHatMode = (chinaHatMode + 1) % 2));

					list.add(new ModuleCard("Kill Effect", "Эффект при убийстве", () -> switch (killEffectMode) {
						case 2 -> "Копьё";
						case 3 -> "Салют";
						default -> "Молот Тора";
					}, () -> killEffectEnabled, () -> killEffectEnabled = !killEffectEnabled, () -> killEffectMode = (killEffectMode % 3) + 1));

					list.add(new ModuleCard("Player Trails", "Светящийся след", () -> "Линия",
							() -> trailsEnabled, () -> trailsEnabled = !trailsEnabled, null));

					list.add(new ModuleCard("Jump Circles", "Круги при прыжке", () -> "Неон",
							() -> jumpCirclesEnabled, () -> jumpCirclesEnabled = !jumpCirclesEnabled, null));

					list.add(new ModuleCard("Block Grid", "Сетка блоков вокруг", () -> "Сетка",
							() -> blockGridEnabled, () -> blockGridEnabled = !blockGridEnabled, null));

					list.add(new ModuleCard("Chest Aura", "Кольца сундуков", () -> "Изумруд",
							() -> chestFxEnabled, () -> chestFxEnabled = !chestFxEnabled, null));

					list.add(new ModuleCard("Hit Particles", "Искры при атаке", () -> switch (particleStyle) {
						case 1 -> "Магия";
						case 2 -> "Сердца";
						default -> "Звёзды";
					}, () -> hitParticlesEnabled, () -> hitParticlesEnabled = !hitParticlesEnabled, () -> particleStyle = (particleStyle + 1) % 3));
				}
				case 1 -> { // HUD
					list.add(new ModuleCard("Rostvisual", "Полукруглый знак", () -> "Капсула",
							() -> watermarkEnabled, () -> watermarkEnabled = !watermarkEnabled, null));

					list.add(new ModuleCard("Target HUD", "Скин и HP цели", () -> "Aura",
							() -> targetHudEnabled, () -> targetHudEnabled = !targetHudEnabled, null));

					list.add(new ModuleCard("Potion HUD", "Таймер зелий слева", () -> "Зелья",
							() -> potionHudEnabled, () -> potionHudEnabled = !potionHudEnabled, null));

					list.add(new ModuleCard("Top HP", "Здоровье сверху", () -> "Центр",
							() -> topHpEnabled, () -> topHpEnabled = !topHpEnabled, null));

					list.add(new ModuleCard("Keystrokes", "Клавиши WASD", () -> "Мини",
							() -> keystrokesEnabled, () -> keystrokesEnabled = !keystrokesEnabled, null));

					list.add(new ModuleCard("Hit Marker", "Крестик на прицеле", () -> "Крест",
							() -> hitMarkerEnabled, () -> hitMarkerEnabled = !hitMarkerEnabled, null));
				}
				case 2 -> { // Utilities
					list.add(new ModuleCard("Crit Sound", "Звук при крите", () -> switch (critSoundMode) {
						case 2 -> "Аметист";
						case 3 -> "Опыт";
						default -> "Колокол";
					}, () -> critSoundEnabled, () -> critSoundEnabled = !critSoundEnabled, () -> critSoundMode = (critSoundMode % 3) + 1));

					list.add(new ModuleCard("Full Bright", "Свет в темноте", () -> "Макс",
							() -> fullBrightEnabled, () -> fullBrightEnabled = !fullBrightEnabled, null));

					list.add(new ModuleCard("Custom Sky", "Время суток неба", () -> switch (skyMode) {
						case 2 -> "Ночь";
						case 3 -> "День";
						default -> "Закат";
					}, () -> customSkyEnabled, () -> customSkyEnabled = !customSkyEnabled, () -> skyMode = (skyMode % 3) + 1));

					list.add(new ModuleCard("No Weather", "Убрать дождь и снег", () -> "Чисто",
							() -> noWeatherEnabled, () -> noWeatherEnabled = !noWeatherEnabled, null));

					list.add(new ModuleCard("Auto Sprint", "Автоматический бег", () -> "Вперёд",
							() -> autoSprintEnabled, () -> autoSprintEnabled = !autoSprintEnabled, null));

					list.add(new ModuleCard("No Hurt Cam", "Без тряски экрана", () -> "PvP",
							() -> noHurtCamEnabled, () -> noHurtCamEnabled = !noHurtCamEnabled, null));

					list.add(new ModuleCard("FPS Boost", "Отключает облака", () -> "+FPS",
							() -> fpsBoostEnabled, () -> fpsBoostEnabled = !fpsBoostEnabled, null));
				}
				default -> { // Theme (шестерёнка)
					list.add(new ModuleCard("Violet Neon", "Фирменный стиль", () -> "Violet", () -> hudTheme == 0, () -> hudTheme = 0, null));
					list.add(new ModuleCard("Cyber Cyan", "Голубой неон", () -> "Cyan", () -> hudTheme == 1, () -> hudTheme = 1, null));
					list.add(new ModuleCard("Crimson Sunset", "Малиновый стиль", () -> "Crimson", () -> hudTheme == 2, () -> hudTheme = 2, null));
					list.add(new ModuleCard("Royal Gold", "Золотой премиум", () -> "Gold", () -> hudTheme == 3, () -> hudTheme = 3, null));
				}
			}
			return list;
		}

		private List<ModuleCard> getVisibleCards() {
			if (searchQuery.isEmpty()) return getTabCards(topTab);
			List<ModuleCard> res = new ArrayList<>();
			String q = searchQuery.toLowerCase(Locale.ROOT);
			for (int t : List.of(0, 1, 2, 4)) {
				for (ModuleCard card : getTabCards(t)) {
					if (card.name.toLowerCase(Locale.ROOT).contains(q) || card.desc.toLowerCase(Locale.ROOT).contains(q)) {
						res.add(card);
					}
				}
			}
			return res;
		}
		@Override
		public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
			context.fill(0, 0, this.width, this.height, 0x2408080D);
		}

		@Override
		public void render(DrawContext context, int mouseX, int mouseY, float delta) {
			this.renderBackground(context, mouseX, mouseY, delta);

			int winW = Math.min(350, this.width - 24);
			int winH = Math.min(182, this.height - 46);
			int wx = (this.width - winW) / 2;
			int wy = (this.height - winH) / 2 - 8;
			int accent = getAccentColor();

			drawRoundedRect(context, wx - 1, wy - 1, winW + 2, winH + 2, 13, 0x33FFFFFF);
			drawRoundedRect(context, wx, wy, winW, winH, 12, 0xCC111116);

			List<String> tabs = List.of("Visuals", "HUD", "Utilities", "Binds");
			int tx = wx + 12;
			int ty = wy + 10;
			for (int i = 0; i < tabs.size(); i++) {
				String label = tabs.get(i);
				int tw = this.textRenderer.getWidth(label);
				boolean active = (topTab == i && !searching);
				context.drawText(this.textRenderer, label, tx, ty, active ? 0xFFFFFFFF : 0xFF7E7D8B, false);
				if (active) {
					drawRoundedRect(context, tx, ty + 11, tw, 2, 1, accent);
				}
				tx += tw + 13;
			}

			int gearX = wx + winW - 22;
			int searchX = gearX - 18;
			context.drawText(this.textRenderer, "⌕", searchX, ty - 1, searching ? accent : 0xFF9B9AA8, false);
			context.drawText(this.textRenderer, "⚙", gearX, ty - 1, (topTab == 4) ? accent : 0xFF9B9AA8, false);

			if (searching) {
				drawRoundedRect(context, wx + 10, wy + 24, winW - 20, 15, 5, 0xE61B1A24);
				String sTxt = searchQuery.isEmpty() ? "Введите название модуля..." : searchQuery + "_";
				context.drawText(this.textRenderer, sTxt, wx + 15, wy + 28, searchQuery.isEmpty() ? 0xFF6B6A7B : 0xFFFFFFFF, false);
			}

			if (topTab == 3 && !searching) {
				renderKeyboardBindsTab(context, wx + 10, wy + 27, winW - 20, winH - 34, accent);
			} else {
				List<ModuleCard> cards = getVisibleCards();
				int perPage = 6;
				int maxPage = Math.max(0, (cards.size() - 1) / perPage);
				if (page > maxPage) page = maxPage;

				int startIdx = page * perPage;
				int startY = searching ? (wy + 43) : (wy + 29);
				int gapX = 8;
				int gapY = 6;
				int cardW = (winW - 20 - gapX) / 2;
				int cardH = 38;

				for (int i = 0; i < perPage && (startIdx + i) < cards.size(); i++) {
					ModuleCard c = cards.get(startIdx + i);
					int col = i % 2;
					int row = i / 2;
					int cx = wx + 10 + col * (cardW + gapX);
					int cy = startY + row * (cardH + gapY);
					if (cy + cardH > wy + winH - 12) break;

					boolean on = c.enabled().get();
					drawRoundedRect(context, cx, cy, cardW, cardH, 8, on ? 0xE61B1A24 : 0xCC17161F);

					context.drawText(this.textRenderer, c.name(), cx + 9, cy + 8, on ? 0xFFFFFFFF : 0xFF9A99A8, false);
					String sub = c.mode().get().isEmpty() ? c.desc() : c.mode().get();
					context.drawText(this.textRenderer, sub, cx + 9, cy + 21, on ? getSecondaryTextColor() : 0xFF5D5C6D, false);

					int swW = 24;
					int swH = 12;
					int sx = cx + cardW - swW - 8;
					int sy = cy + 13;

					if (c.cycle() != null) {
						context.drawText(this.textRenderer, "...", sx - 14, cy + 12, 0xFF7B7A8B, false);
					}

					drawRoundedRect(context, sx, sy, swW, swH, 6, on ? accent : 0xFF2C2B38);
					int knobX = on ? (sx + swW - 10) : (sx + 2);
					drawRoundedRect(context, knobX, sy + 2, 8, 8, 4, 0xFFFFFFFF);
				}

				if (maxPage > 0) {
					int dotsW = (maxPage + 1) * 10;
					int dx = wx + (winW - dotsW) / 2;
					int dy = wy + winH - 9;
					for (int p = 0; p <= maxPage; p++) {
						drawRoundedRect(context, dx + p * 10, dy, p == page ? 6 : 4, 4, 2, p == page ? accent : 0xFF4A4958);
					}
				}
			}

			int dockW = 148;
			int dockH = 22;
			int dockX = (this.width - dockW) / 2;
			int dockY = wy + winH + 6;
			drawRoundedRect(context, dockX - 1, dockY - 1, dockW + 2, dockH + 2, 8, 0x33FFFFFF);
			drawRoundedRect(context, dockX, dockY, dockW, dockH, 7, 0xD9111116);

			List<String> dockIcons = List.of("✦", "▣", "⚙", "⌨", "◈");
			for (int i = 0; i < dockIcons.size(); i++) {
				int ix = dockX + 8 + i * 27;
				int iy = dockY + 3;
				boolean act = (topTab == i);
				if (act) {
					drawRoundedRect(context, ix, iy, 22, 16, 5, getAccentSoftColor());
				}
				context.drawText(this.textRenderer, dockIcons.get(i), ix + 7, iy + 4, act ? accent : 0xFF8B8A99, false);
			}
		}

		private void renderKeyboardBindsTab(DrawContext ctx, int x, int y, int w, int h, int accent) {
			drawRoundedRect(ctx, x, y, w, 92, 7, 0xCC181721);

			int keyGap = 2;
			int keyH = 12;

			for (int r = 0; r < KB_LABELS.size(); r++) {
				int cols = KB_LABELS.get(r).size();
				int ky = y + 4 + r * (keyH + 2);
				int rowInnerW = w - 6;

				if (r == 5) {
					List<Integer> widths = List.of(32, 32, rowInnerW - 68);
					int curX = x + 3;
					for (int c = 0; c < 3; c++) {
						int kw = widths.get(c);
						drawSingleKey(ctx, curX, ky, kw, keyH, KB_LABELS.get(r).get(c), KB_CODES.get(r).get(c), accent);
						curX += kw + keyGap;
					}
				} else {
					int kw = (rowInnerW - keyGap * (cols - 1)) / cols;
					int totalW = kw * cols + keyGap * (cols - 1);
					int startX = x + (w - totalW) / 2;
					for (int c = 0; c < cols; c++) {
						int kx = startX + c * (kw + keyGap);
						drawSingleKey(ctx, kx, ky, kw, keyH, KB_LABELS.get(r).get(c), KB_CODES.get(r).get(c), accent);
					}
				}
			}

			int py = y + 95;
			int ph = h - 95;
			drawRoundedRect(ctx, x, py, w, ph, 7, 0xCC181721);

			String keyTitle = "Клавиша " + getSelectedKeyLabel() + " -> " + formatActionHuman(keyBindingsMap.get(selectedKeyCode));
			ctx.drawText(this.textRenderer, keyTitle, x + 7, py + 4, 0xFFFFFFFF, false);

			List<String> types = List.of("Команда", "Модуль", "Свап");
			int tx = x + 7;
			int ty = py + 15;
			for (int i = 0; i < types.size(); i++) {
				int tw = this.textRenderer.getWidth(types.get(i)) + 8;
				boolean active = (actionType == i);
				drawRoundedRect(ctx, tx, ty, tw, 13, 4, active ? accent : 0xFF242330);
				ctx.drawText(this.textRenderer, types.get(i), tx + 4, ty + 3, active ? 0xFFFFFFFF : 0xFF9D9CAC, false);
				tx += tw + 4;
			}

			int valY = py + 31;
			int valW = w - 76;
			drawRoundedRect(ctx, x + 7, valY, valW, 15, 4, 0xFF121117);

			if (actionType == 0) {
				String disp = typingCommand ? (cmdInput + "_") : cmdInput;
				ctx.drawText(this.textRenderer, disp, x + 11, valY + 4, typingCommand ? 0xFFFFFFFF : getSecondaryTextColor(), false);
			} else if (actionType == 1) {
				ctx.drawText(this.textRenderer, ALL_MODULES.get(moduleIndex), x + 11, valY + 4, getSecondaryTextColor(), false);
			} else {
				String swapName = (swapIndex == 1) ? "Копьё+Рука" : "Булава+Меч";
				ctx.drawText(this.textRenderer, swapName, x + 11, valY + 4, getSecondaryTextColor(), false);
			}

			int saveX = x + w - 65;
			drawRoundedRect(ctx, saveX, valY, 32, 15, 4, accent);
			ctx.drawText(this.textRenderer, "Ок", saveX + 10, valY + 4, 0xFFFFFFFF, false);

			int delX = x + w - 30;
			drawRoundedRect(ctx, delX, valY, 24, 15, 4, 0xFF2B2A36);
			ctx.drawText(this.textRenderer, "Х", delX + 9, valY + 4, 0xFFFF6B8B, false);
		}

		private void drawSingleKey(DrawContext ctx, int kx, int ky, int kw, int kh, String lbl, int code, int accent) {
			boolean selected = (code == selectedKeyCode);
			boolean hasBind = keyBindingsMap.containsKey(code);
			int bg = selected ? accent : (hasBind ? 0xFF2B283A : 0xFF22212D);
			drawRoundedRect(ctx, kx, ky, kw, kh, 3, bg);

			if (hasBind && !selected) {
				ctx.fill(kx + 2, ky + kh - 2, kx + kw - 2, ky + kh - 1, accent);
			}
			int lw = this.textRenderer.getWidth(lbl);
			ctx.drawText(this.textRenderer, lbl, kx + (kw - lw) / 2, ky + 2,
					selected ? 0xFFFFFFFF : (hasBind ? getSecondaryTextColor() : 0xFFB0AFBE), false);
		}
		@Override
		public boolean mouseClicked(Click click, boolean doubled) {
			double mouseX = click.x();
			double mouseY = click.y();

			int winW = Math.min(350, this.width - 24);
			int winH = Math.min(182, this.height - 46);
			int wx = (this.width - winW) / 2;
			int wy = (this.height - winH) / 2 - 8;

			int dockW = 148;
			int dockH = 22;
			int dockX = (this.width - dockW) / 2;
			int dockY = wy + winH + 6;
			if (mouseX >= dockX && mouseX <= dockX + dockW && mouseY >= dockY && mouseY <= dockY + dockH) {
				for (int i = 0; i < 5; i++) {
					int ix = dockX + 8 + i * 27;
					if (mouseX >= ix && mouseX <= ix + 22) {
						topTab = i;
						page = 0;
						searching = false;
						searchQuery = "";
						if (topTab == 3) syncEditorFromSelectedKey();
						return true;
					}
				}
				return true;
			}

			if (mouseX < wx || mouseX > wx + winW || mouseY < wy || mouseY > wy + winH) {
				if (watermarkEnabled && mouseX >= wmX && mouseX <= wmX + 85 && mouseY >= wmY && mouseY <= wmY + 20) {
					draggingHud = 1;
					return true;
				}
				if (potionHudEnabled && mouseX >= potX && mouseX <= potX + 114 && mouseY >= Math.max(0, potY) && mouseY <= Math.max(0, potY) + 80) {
					draggingHud = 2;
					return true;
				}
				int curThudX = (thudX >= 0) ? thudX : (this.width / 2 + 16);
				int curThudY = (thudY >= 0) ? thudY : (this.height / 2 + 34);
				if (targetHudEnabled && mouseX >= curThudX && mouseX <= curThudX + 132 && mouseY >= curThudY && mouseY <= curThudY + 34) {
					draggingHud = 3;
					return true;
				}
				this.close();
				return true;
			}

			List<String> tabs = List.of("Visuals", "HUD", "Utilities", "Binds");
			int tx = wx + 12;
			int ty = wy + 10;
			for (int i = 0; i < tabs.size(); i++) {
				int tw = this.textRenderer.getWidth(tabs.get(i));
				if (mouseX >= tx - 3 && mouseX <= tx + tw + 3 && mouseY >= ty - 3 && mouseY <= ty + 14) {
					topTab = i;
					page = 0;
					searching = false;
					searchQuery = "";
					if (topTab == 3) syncEditorFromSelectedKey();
					return true;
				}
				tx += tw + 13;
			}

			int gearX = wx + winW - 22;
			int searchX = gearX - 18;
			if (mouseX >= searchX - 4 && mouseX <= searchX + 12 && mouseY >= ty - 4 && mouseY <= ty + 14) {
				searching = !searching;
				if (!searching) searchQuery = "";
				page = 0;
				return true;
			}
			if (mouseX >= gearX - 4 && mouseX <= gearX + 12 && mouseY >= ty - 4 && mouseY <= ty + 14) {
				topTab = 4;
				page = 0;
				searching = false;
				searchQuery = "";
				return true;
			}

			if (topTab == 3 && !searching) {
				return handleKeyboardTabClick(mouseX, mouseY, wx + 10, wy + 27, winW - 20, winH - 34);
			}

			List<ModuleCard> cards = getVisibleCards();
			int perPage = 6;
			int maxPage = Math.max(0, (cards.size() - 1) / perPage);
			if (maxPage > 0 && mouseY >= wy + winH - 14) {
				page = (page + 1) % (maxPage + 1);
				return true;
			}

			int startIdx = page * perPage;
			int startY = searching ? (wy + 43) : (wy + 29);
			int gapX = 8;
			int gapY = 6;
			int cardW = (winW - 20 - gapX) / 2;
			int cardH = 38;

			for (int i = 0; i < perPage && (startIdx + i) < cards.size(); i++) {
				ModuleCard c = cards.get(startIdx + i);
				int col = i % 2;
				int row = i / 2;
				int cx = wx + 10 + col * (cardW + gapX);
				int cy = startY + row * (cardH + gapY);

				if (mouseX >= cx && mouseX <= cx + cardW && mouseY >= cy && mouseY <= cy + cardH) {
					int sx = cx + cardW - 32;
					if (c.cycle() != null && mouseX >= sx - 20 && mouseX < sx) {
						c.cycle().run();
					} else {
						c.toggle().run();
					}
					saveConfig();
					return true;
				}
			}

			return super.mouseClicked(click, doubled);
		}

		@Override
		public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
			List<ModuleCard> cards = getVisibleCards();
			int maxPage = Math.max(0, (cards.size() - 1) / 6);
			if (maxPage > 0) {
				if (verticalAmount < 0) page = (page + 1) % (maxPage + 1);
				else if (verticalAmount > 0) page = (page + maxPage) % (maxPage + 1);
				return true;
			}
			return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
		}

		@Override
		public boolean mouseDragged(Click click, double offsetX, double offsetY) {
			if (draggingHud == 1) {
				wmX = MathHelper.clamp((int) click.x() - 30, 2, this.width - 70);
				wmY = MathHelper.clamp((int) click.y() - 8, 2, this.height - 20);
				return true;
			} else if (draggingHud == 2) {
				potX = MathHelper.clamp((int) click.x() - 50, 2, this.width - 116);
				potY = MathHelper.clamp((int) click.y() - 10, 2, this.height - 40);
				return true;
			} else if (draggingHud == 3) {
				thudX = MathHelper.clamp((int) click.x() - 60, 2, this.width - 134);
				thudY = MathHelper.clamp((int) click.y() - 15, 2, this.height - 36);
				return true;
			}
			return super.mouseDragged(click, offsetX, offsetY);
		}

		@Override
		public boolean mouseReleased(Click click) {
			if (draggingHud != 0) {
				draggingHud = 0;
				saveConfig();
				return true;
			}
			return super.mouseReleased(click);
		}

		private boolean handleKeyboardTabClick(double mouseX, double mouseY, int x, int y, int w, int h) {
			int keyGap = 2;
			int keyH = 12;

			for (int r = 0; r < KB_LABELS.size(); r++) {
				int cols = KB_LABELS.get(r).size();
				int ky = y + 4 + r * (keyH + 2);
				int rowInnerW = w - 6;

				if (r == 5) {
					List<Integer> widths = List.of(32, 32, rowInnerW - 68);
					int curX = x + 3;
					for (int c = 0; c < 3; c++) {
						int kw = widths.get(c);
						if (mouseX >= curX && mouseX <= curX + kw && mouseY >= ky && mouseY <= ky + keyH) {
							selectedKeyCode = KB_CODES.get(r).get(c);
							typingCommand = false;
							syncEditorFromSelectedKey();
							return true;
						}
						curX += kw + keyGap;
					}
				} else {
					int kw = (rowInnerW - keyGap * (cols - 1)) / cols;
					int totalW = kw * cols + keyGap * (cols - 1);
					int startX = x + (w - totalW) / 2;
					for (int c = 0; c < cols; c++) {
						int kx = startX + c * (kw + keyGap);
						if (mouseX >= kx && mouseX <= kx + kw && mouseY >= ky && mouseY <= ky + keyH) {
							selectedKeyCode = KB_CODES.get(r).get(c);
							typingCommand = false;
							syncEditorFromSelectedKey();
							return true;
						}
					}
				}
			}

			int py = y + 95;
			List<String> types = List.of("Команда", "Модуль", "Свап");
			int tx = x + 7;
			int ty = py + 15;
			for (int i = 0; i < types.size(); i++) {
				int tw = this.textRenderer.getWidth(types.get(i)) + 8;
				if (mouseX >= tx && mouseX <= tx + tw && mouseY >= ty && mouseY <= ty + 13) {
					actionType = i;
					typingCommand = (i == 0);
					return true;
				}
				tx += tw + 4;
			}

			int valY = py + 31;
			int valW = w - 76;
			if (mouseX >= x + 7 && mouseX <= x + 7 + valW && mouseY >= valY && mouseY <= valY + 15) {
				if (actionType == 0) typingCommand = !typingCommand;
				else if (actionType == 1) moduleIndex = (moduleIndex + 1) % ALL_MODULES.size();
				else swapIndex = (swapIndex + 1) % 2;
				return true;
			}

			int saveX = x + w - 65;
			if (mouseX >= saveX && mouseX <= saveX + 32 && mouseY >= valY && mouseY <= valY + 15) {
				typingCommand = false;
				if (actionType == 0) {
					if (!cmdInput.isBlank()) keyBindingsMap.put(selectedKeyCode, "CMD:" + cmdInput.trim());
				} else if (actionType == 1) {
					keyBindingsMap.put(selectedKeyCode, "MOD:" + ALL_MODULES.get(moduleIndex));
				} else {
					keyBindingsMap.put(selectedKeyCode, "SWAP:" + swapIndex);
				}
				saveConfig();
				return true;
			}

			int delX = x + w - 30;
			if (mouseX >= delX && mouseX <= delX + 24 && mouseY >= valY && mouseY <= valY + 15) {
				typingCommand = false;
				keyBindingsMap.remove(selectedKeyCode);
				saveConfig();
				return true;
			}

			return true;
		}

		@Override
		public boolean charTyped(net.minecraft.client.input.CharInput input) {
			String s = input.asString();
			if (s.isEmpty()) return super.charTyped(input);

			if (topTab == 3 && typingCommand) {
				if (cmdInput.length() < 32) cmdInput += s;
				return true;
			}
			if (searching && searchQuery.length() < 16) {
				searchQuery += s;
				page = 0;
				return true;
			}
			return super.charTyped(input);
		}

		@Override
		public boolean keyPressed(net.minecraft.client.input.KeyInput input) {
			int key = input.key();
			if (topTab == 3 && typingCommand) {
				if (key == GLFW.GLFW_KEY_BACKSPACE && !cmdInput.isEmpty()) {
					cmdInput = cmdInput.substring(0, cmdInput.length() - 1);
					return true;
				}
				if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_ESCAPE) {
					typingCommand = false;
					if (!cmdInput.isBlank()) {
						keyBindingsMap.put(selectedKeyCode, "CMD:" + cmdInput.trim());
						saveConfig();
					}
					return true;
				}
			}
			if (searching && key == GLFW.GLFW_KEY_BACKSPACE && !searchQuery.isEmpty()) {
				searchQuery = searchQuery.substring(0, searchQuery.length() - 1);
				page = 0;
				return true;
			}
			return super.keyPressed(input);
		}

		@Override
		public boolean shouldPause() {
			return false;
		}
	}
}
