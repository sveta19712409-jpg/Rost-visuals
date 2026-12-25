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
import net.minecraft.sound.SoundCategory;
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
	// Бой (Combat FX) — выключено по умолчанию
	public static boolean killEffectEnabled = false;
	public static int killEffectMode = 1;      // 1 = Молот Тора, 2 = Золотое копьё, 3 = Неон-взрыв
	public static boolean hitAuraEnabled = false;
	public static int hitAuraMode = 0;         // 0 = В цвет GUI, 1 = Жёлтый, 2 = Радуга, 3 = Чёрный
	public static boolean hitParticlesEnabled = false;
	public static int particleStyle = 0;       // 0 = Звёзды, 1 = Магия, 2 = Сердечки
	public static boolean critSoundEnabled = false;
	public static int critSoundMode = 1;       // 1 = Колокольчик, 2 = Аметист, 3 = Опыт
	public static boolean hitMarkerEnabled = false;
	public static boolean hitCounterEnabled = false;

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

	// HUD
	public static boolean watermarkEnabled = true;
	public static boolean targetHudEnabled = false;
	public static boolean potionHudEnabled = false;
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
	private static int hitComboCount = 0;
	private static boolean wasOnGround = true;

	private static boolean effectActive = false;
	private static int activeEffectType = 0;
	private static double effX, effY, effZ;
	private static int effTicks = 0;

	private static LivingEntity auraTarget = null;
	private static int auraTicks = 0;

	private static double chestFxX, chestFxY, chestFxZ;
	private static int chestFxTicks = 0;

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
					client.send(() -> client.setScreen(new WasterStyleScreen()));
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
				client.setScreen(new WasterStyleScreen());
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

			if (trailsEnabled && (Math.abs(client.player.getVelocity().x) > 0.04 || Math.abs(client.player.getVelocity().z) > 0.04)) {
				DustParticleEffect trailDust = new DustParticleEffect(getAccentColor() & 0x00FFFFFF, 0.65f);
				client.world.addParticleClient(trailDust, client.player.getX(), client.player.getY() + 0.25, client.player.getZ(), 0, 0.01, 0);
			}

			if (blockGridEnabled && client.player.age % 2 == 0) {
				int px = MathHelper.floor(client.player.getX());
				int pz = MathHelper.floor(client.player.getZ());
				double py = client.player.getY() + 0.03;
				DustParticleEffect gridDust = new DustParticleEffect(getAccentColor() & 0x00FFFFFF, 0.55f);

				for (int dx = -3; dx <= 3; dx++) {
					for (int dz = -3; dz <= 3; dz++) {
						if (Math.abs(dx) + Math.abs(dz) > 4) continue;
						double bx = px + dx;
						double bz = pz + dz;
						client.world.addParticleClient(gridDust, bx, py, bz, 0, 0, 0);
						client.world.addParticleClient(gridDust, bx + 0.5, py, bz, 0, 0, 0);
						client.world.addParticleClient(gridDust, bx, py, bz + 0.5, 0, 0, 0);
					}
				}
			}

			if (chestFxTicks > 0) {
				chestFxTicks--;
				double progress = (24 - chestFxTicks) / 24.0;
				DustParticleEffect emeraldGlow = new DustParticleEffect(0x2EFF7A, 1.0f);
				DustParticleEffect goldGlow = new DustParticleEffect(0xFFD147, 0.9f);

				double spiralY = chestFxY + progress * 1.1;
				for (int i = 0; i < 4; i++) {
					double ang = progress * Math.PI * 4.0 + (Math.PI * 0.5 * i);
					double rad = 0.65 * (1.0 - progress * 0.4);
					client.world.addParticleClient(i % 2 == 0 ? emeraldGlow : goldGlow,
							chestFxX + Math.cos(ang) * rad, spiralY, chestFxZ + Math.sin(ang) * rad,
							0, 0.03, 0);
				}
				if (chestFxTicks % 3 == 0) {
					client.world.addParticleClient(ParticleTypes.HAPPY_VILLAGER,
							chestFxX + (client.world.random.nextDouble() - 0.5) * 0.9,
							chestFxY + 0.3,
							chestFxZ + (client.world.random.nextDouble() - 0.5) * 0.9,
							0, 0.08, 0);
				}
			}

						if (chinaHatEnabled && !client.options.getPerspective().isFirstPerson()) {
				double baseX = client.player.getX();
				double baseY = client.player.getY() + client.player.getHeight() + 0.10;
				double baseZ = client.player.getZ();
				int baseRgb = getAccentColor() & 0x00FFFFFF;

				for (int ring = 0; ring < 3; ring++) {
					double radius = 0.58 - ring * 0.21;
					double ry = baseY + ring * 0.15;
					int points = 20 - ring * 5;
					for (int i = 0; i < points; i++) {
						double angle = (Math.PI * 2.0 * i) / points + (client.player.age * 0.06);
						double px = baseX + Math.cos(angle) * radius;
						double pz = baseZ + Math.sin(angle) * radius;
						int color = baseRgb;
						if (chinaHatMode == 1) {
							float hue = (float) (((System.currentTimeMillis() % 3000L) / 3000.0) + (i / (double) Math.max(1, points))) % 1.0f;
							color = Color.HSBtoRGB(hue, 0.85f, 1.0f) & 0x00FFFFFF;
						}
						client.world.addParticleClient(new DustParticleEffect(color, 0.72f), px, ry, pz, 0, 0, 0);
					}
				}
			}

			boolean onGround = client.player.isOnGround();
			if (jumpCirclesEnabled && wasOnGround && !onGround && client.player.getVelocity().y > 0.05) {
				jumpCircles.add(new JumpCircle(client.player.getX(), client.player.getY() + 0.04, client.player.getZ()));
			}
			wasOnGround = onGround;

			if (!jumpCircles.isEmpty()) {
				DustParticleEffect circleDust = new DustParticleEffect(getAccentColor() & 0x00FFFFFF, 0.85f);
				Iterator<JumpCircle> it = jumpCircles.iterator();
				while (it.hasNext()) {
					JumpCircle jc = it.next();
					jc.age++;
					double radius = 0.35 + jc.age * 0.11;
					for (int i = 0; i < 24; i++) {
						double a = (Math.PI * 2.0 * i) / 24.0;
						client.world.addParticleClient(circleDust, jc.x + Math.cos(a) * radius, jc.y, jc.z + Math.sin(a) * radius, 0, 0, 0);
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

					for (int i = 0; i < 16; i++) {
						double ang = (Math.PI * 2.0 * i) / 16.0 + auraTicks * 0.45;
						double px = tx + Math.cos(ang) * r;
						double pz = tz + Math.sin(ang) * r;

						int rgb = switch (hitAuraMode) {
							case 1 -> (i % 2 == 0) ? 0xFFE600 : 0xFFFF88;
							case 2 -> Color.HSBtoRGB((float) (((System.currentTimeMillis() % 2000L) / 2000.0) + (i / 16.0)) % 1.0f, 0.9f, 1.0f) & 0x00FFFFFF;
							case 3 -> (i % 2 == 0) ? 0x111116 : 0x2A2A35;
							default -> (i % 2 == 0) ? 0xFFFFFF : (getAccentColor() & 0x00FFFFFF);
						};

						client.world.addParticleClient(new DustParticleEffect(rgb, 1.1f), px, ty, pz, 0, 0.03, 0);
					}

					if (hitAuraMode == 3) {
						client.world.addParticleClient(ParticleTypes.SMOKE, tx + Math.cos(auraTicks) * 0.6,
								ty + 0.3, tz + Math.sin(auraTicks) * 0.6, 0, 0.03, 0);
					} else {
						client.world.addParticleClient(ParticleTypes.END_ROD, tx + Math.cos(auraTicks) * 0.6,
								ty + 0.3, tz + Math.sin(auraTicks) * 0.6, 0, 0.04, 0);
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
					hitComboCount = 0;
				} else if (System.currentTimeMillis() - lastTargetTime > 4000L) {
					currentTarget = null;
					hitComboCount = 0;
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
				long now = System.currentTimeMillis();
				if (currentTarget == living && now - lastHitMarkerTime < 3000L) {
					hitComboCount++;
				} else {
					hitComboCount = 1;
				}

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
			case "Килл-эффект" -> killEffectEnabled = !killEffectEnabled;
			case "Hit Aura" -> hitAuraEnabled = !hitAuraEnabled;
			case "Таймер хитов" -> hitCounterEnabled = !hitCounterEnabled;
			case "Партиклы удара" -> hitParticlesEnabled = !hitParticlesEnabled;
			case "Звук крита" -> critSoundEnabled = !critSoundEnabled;
			case "Хитмаркер" -> hitMarkerEnabled = !hitMarkerEnabled;
			case "China Hat" -> chinaHatEnabled = !chinaHatEnabled;
			case "Jump Circles" -> jumpCirclesEnabled = !jumpCirclesEnabled;
			case "Сетка блоков" -> blockGridEnabled = !blockGridEnabled;
			case "Эффект сундука" -> chestFxEnabled = !chestFxEnabled;
			case "Player Trails" -> trailsEnabled = !trailsEnabled;
			case "Full Bright" -> fullBrightEnabled = !fullBrightEnabled;
			case "No Hurt Cam" -> noHurtCamEnabled = !noHurtCamEnabled;
			case "FPS Boost" -> fpsBoostEnabled = !fpsBoostEnabled;
			case "Приятное небо" -> customSkyEnabled = !customSkyEnabled;
			case "Без погоды" -> noWeatherEnabled = !noWeatherEnabled;
			case "Auto Sprint" -> autoSprintEnabled = !autoSprintEnabled;
			case "Rostvisual" -> watermarkEnabled = !watermarkEnabled;
			case "Таймер зелий" -> potionHudEnabled = !potionHudEnabled;
			case "Target HUD" -> targetHudEnabled = !targetHudEnabled;
			case "Моё HP сверху" -> topHpEnabled = !topHpEnabled;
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
			case 1 -> 0xFF00D4FF;
			case 2 -> 0xFFFF2E63;
			case 3 -> 0xFFFFC93C;
			default -> 0xFF7B42F6;
		};
	}

	public static int getAccentSoftColor() {
		return switch (hudTheme) {
			case 1 -> 0x3800D4FF;
			case 2 -> 0x38FF2E63;
			case 3 -> 0x38FFC93C;
			default -> 0x387B42F6;
		};
	}

	public static int getSecondaryTextColor() {
		return switch (hudTheme) {
			case 1 -> 0xFF9BE8FF;
			case 2 -> 0xFFFFA6BD;
			case 3 -> 0xFFFFE9A6;
			default -> 0xFFCBB6FF;
		};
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
			int bw = client.textRenderer.getWidth(brand) + 16;
			int bx = 10;
			int by = 8;
			context.fill(bx, by, bx + bw, by + 16, 0xCC121117);
			context.fill(bx, by, bx + 2, by + 16, accent);
			context.drawText(client.textRenderer, brand, bx + 8, by + 4, 0xFFFFFFFF, false);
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

		if (hitCounterEnabled && hitComboCount > 0 && now - lastHitMarkerTime < 3000L) {
			int secLeft = (int) Math.ceil((3000L - (now - lastHitMarkerTime)) / 1000.0);
			String hitStr = "HIT x" + hitComboCount + "  " + secLeft + "s";
			int hw = client.textRenderer.getWidth(hitStr) + 12;
			int hx = sw / 2 - hw / 2;
			int hy = sh / 2 + 16;

			context.fill(hx, hy, hx + hw, hy + 13, 0xCC121117);
			context.fill(hx, hy + 12, hx + (int) (hw * ((3000L - (now - lastHitMarkerTime)) / 3000.0f)), hy + 13, accent);
			context.drawCenteredTextWithShadow(client.textRenderer, hitStr, sw / 2, hy + 2, 0xFFFFFFFF);
		}

		if (potionHudEnabled) {
			Collection<StatusEffectInstance> effects = client.player.getStatusEffects();
			if (!effects.isEmpty()) {
				int px = 10;
				int py = sh / 2 - (effects.size() * 13) / 2;
				int pw = 114;
				int ph = 16 + effects.size() * 12;

				context.fill(px, py, px + pw, py + ph, 0xCC121117);
				context.fill(px, py, px + pw, py + 1, accent);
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

			int bw = client.textRenderer.getWidth(hpStr) + 14;
			int bx = sw / 2 - bw / 2;
			int by = 24;

			context.fill(bx, by, bx + bw, by + 15, 0xCC121117);
			context.fill(bx, by + 14, bx + bw, by + 15, accent);
			int textColor = myHp <= 6.0f ? 0xFFFF4D6D : getSecondaryTextColor();
			context.drawCenteredTextWithShadow(client.textRenderer, hpStr, sw / 2, by + 3, textColor);
		}

		if (keystrokesEnabled) {
			int kx = 12;
			int ky = watermarkEnabled ? 30 : 12;
			drawKeyBox(context, client, "W", kx + 22, ky, client.options.forwardKey.isPressed(), accent);
			drawKeyBox(context, client, "A", kx, ky + 22, client.options.leftKey.isPressed(), accent);
			drawKeyBox(context, client, "S", kx + 22, ky + 22, client.options.backKey.isPressed(), accent);
			drawKeyBox(context, client, "D", kx + 44, ky + 22, client.options.rightKey.isPressed(), accent);
		}

		if (!targetHudEnabled || currentTarget == null) return;
		LivingEntity target = currentTarget;

		int x = sw / 2 + 16;
		int y = sh / 2 + 34;
		int width = 132;
		int height = 34;

		context.fill(x, y, x + width, y + height, 0xCC121117);
		context.fill(x, y, x + width, y + 1, accent);
		context.fill(x, y + height - 1, x + width, y + height, accent);
		context.fill(x, y, x + 1, y + height, accent);
		context.fill(x + width - 1, y, x + width, y + height, accent);

		int headSize = 24;
		int hx = x + 5;
		int hy = y + 5;
		if (target instanceof AbstractClientPlayerEntity playerTarget) {
			PlayerSkinDrawer.draw(context, playerTarget.getSkin(), hx, hy, headSize);
		} else {
			context.fill(hx, hy, hx + headSize, hy + headSize, getAccentSoftColor());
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

		context.fill(barX, barY, barX + barW, barY + 5, 0xFF221F30);
		int barColor = (hp / maxHp) > 0.30f ? accent : 0xFFFF4D6D;
		context.fill(barX, barY, barX + filledW, barY + 5, barColor);
	}

	private void drawKeyBox(DrawContext context, MinecraftClient client, String label, int x, int y, boolean pressed, int accent) {
		context.fill(x, y, x + 20, y + 20, pressed ? accent : 0xB8121117);
		int tw = client.textRenderer.getWidth(label);
		context.drawText(client.textRenderer, label, x + (20 - tw) / 2, y + 6, pressed ? 0xFFFFFFFF : 0xFFB0AFBE, false);
	}

	public static void saveConfig() {
		try {
			Path path = FabricLoader.getInstance().getConfigDir().resolve("rostvisuals.properties");
			Properties props = new Properties();
			props.setProperty("watermarkEnabled", String.valueOf(watermarkEnabled));
			props.setProperty("killEffectEnabled", String.valueOf(killEffectEnabled));
			props.setProperty("killEffectMode", String.valueOf(killEffectMode));
			props.setProperty("hitAuraEnabled", String.valueOf(hitAuraEnabled));
			props.setProperty("hitAuraMode", String.valueOf(hitAuraMode));
			props.setProperty("hitParticlesEnabled", String.valueOf(hitParticlesEnabled));
			props.setProperty("particleStyle", String.valueOf(particleStyle));
			props.setProperty("critSoundEnabled", String.valueOf(critSoundEnabled));
			props.setProperty("critSoundMode", String.valueOf(critSoundMode));
			props.setProperty("hitMarkerEnabled", String.valueOf(hitMarkerEnabled));
			props.setProperty("hitCounterEnabled", String.valueOf(hitCounterEnabled));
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
			killEffectEnabled = Boolean.parseBoolean(props.getProperty("killEffectEnabled", "false"));
			killEffectMode = Integer.parseInt(props.getProperty("killEffectMode", "1"));
			hitAuraEnabled = Boolean.parseBoolean(props.getProperty("hitAuraEnabled", "false"));
			hitAuraMode = Integer.parseInt(props.getProperty("hitAuraMode", "0"));
			hitParticlesEnabled = Boolean.parseBoolean(props.getProperty("hitParticlesEnabled", "false"));
			particleStyle = Integer.parseInt(props.getProperty("particleStyle", "0"));
			critSoundEnabled = Boolean.parseBoolean(props.getProperty("critSoundEnabled", "false"));
			critSoundMode = Integer.parseInt(props.getProperty("critSoundMode", "1"));
			hitMarkerEnabled = Boolean.parseBoolean(props.getProperty("hitMarkerEnabled", "false"));
			hitCounterEnabled = Boolean.parseBoolean(props.getProperty("hitCounterEnabled", "false"));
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
		private int category = 0;
		private String searchQuery = "";

		private int selectedKeyCode = GLFW.GLFW_KEY_V;
		private int actionType = 0; // 0 = Команда, 1 = Модуль, 2 = Быстрый свап
		private String cmdInput = "/home";
		private int moduleIndex = 0;
		private int swapIndex = 0;
		private boolean typingCommand = false;

		private static final String[] ALL_MODULES = {
				"China Hat", "Сетка блоков", "Эффект сундука", "Hit Aura", "Килл-эффект",
				"Таймер хитов", "Партиклы удара", "Звук крита", "Хитмаркер", "Jump Circles",
				"Player Trails", "Full Bright", "No Hurt Cam", "FPS Boost", "Приятное небо",
				"Без погоды", "Auto Sprint", "Target HUD", "Таймер зелий", "Моё HP сверху", "Keystrokes"
		};

		private static final String[][] KB_LABELS = {
				{"Esc", "F1", "F2", "F3", "F4", "F5", "F6", "F7", "F8", "F9", "F10", "F11", "F12"},
				{"~", "1", "2", "3", "4", "5", "6", "7", "8", "9", "0", "-", "+"},
				{"Tab", "Q", "W", "E", "R", "T", "Y", "U", "I", "O", "P", "[", "]", "\\"},
				{"Caps", "A", "S", "D", "F", "G", "H", "J", "K", "L", ";", "'"},
				{"Shift", "Z", "X", "C", "V", "B", "N", "M", ",", ".", "/"},
				{"Ctrl", "Alt", "Space"}
		};

		private static final int[][] KB_CODES = {
				{GLFW.GLFW_KEY_ESCAPE, GLFW.GLFW_KEY_F1, GLFW.GLFW_KEY_F2, GLFW.GLFW_KEY_F3, GLFW.GLFW_KEY_F4, GLFW.GLFW_KEY_F5, GLFW.GLFW_KEY_F6, GLFW.GLFW_KEY_F7, GLFW.GLFW_KEY_F8, GLFW.GLFW_KEY_F9, GLFW.GLFW_KEY_F10, GLFW.GLFW_KEY_F11, GLFW.GLFW_KEY_F12},
				{GLFW.GLFW_KEY_GRAVE_ACCENT, GLFW.GLFW_KEY_1, GLFW.GLFW_KEY_2, GLFW.GLFW_KEY_3, GLFW.GLFW_KEY_4, GLFW.GLFW_KEY_5, GLFW.GLFW_KEY_6, GLFW.GLFW_KEY_7, GLFW.GLFW_KEY_8, GLFW.GLFW_KEY_9, GLFW.GLFW_KEY_0, GLFW.GLFW_KEY_MINUS, GLFW.GLFW_KEY_EQUAL},
				{GLFW.GLFW_KEY_TAB, GLFW.GLFW_KEY_Q, GLFW.GLFW_KEY_W, GLFW.GLFW_KEY_E, GLFW.GLFW_KEY_R, GLFW.GLFW_KEY_T, GLFW.GLFW_KEY_Y, GLFW.GLFW_KEY_U, GLFW.GLFW_KEY_I, GLFW.GLFW_KEY_O, GLFW.GLFW_KEY_P, GLFW.GLFW_KEY_LEFT_BRACKET, GLFW.GLFW_KEY_RIGHT_BRACKET, GLFW.GLFW_KEY_BACKSLASH},
				{GLFW.GLFW_KEY_CAPS_LOCK, GLFW.GLFW_KEY_A, GLFW.GLFW_KEY_S, GLFW.GLFW_KEY_D, GLFW.GLFW_KEY_F, GLFW.GLFW_KEY_G, GLFW.GLFW_KEY_H, GLFW.GLFW_KEY_J, GLFW.GLFW_KEY_K, GLFW.GLFW_KEY_L, GLFW.GLFW_KEY_SEMICOLON, GLFW.GLFW_KEY_APOSTROPHE},
				{GLFW.GLFW_KEY_LEFT_SHIFT, GLFW.GLFW_KEY_Z, GLFW.GLFW_KEY_X, GLFW.GLFW_KEY_C, GLFW.GLFW_KEY_V, GLFW.GLFW_KEY_B, GLFW.GLFW_KEY_N, GLFW.GLFW_KEY_M, GLFW.GLFW_KEY_COMMA, GLFW.GLFW_KEY_PERIOD, GLFW.GLFW_KEY_SLASH},
				{GLFW.GLFW_KEY_LEFT_CONTROL, GLFW.GLFW_KEY_LEFT_ALT, GLFW.GLFW_KEY_SPACE}
		};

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
				for (int i = 0; i < ALL_MODULES.length; i++) {
					if (ALL_MODULES[i].equals(modName)) {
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
			for (int r = 0; r < KB_CODES.length; r++) {
				for (int c = 0; c < KB_CODES[r].length; c++) {
					if (KB_CODES[r][c] == selectedKeyCode) return KB_LABELS[r][c];
				}
			}
			return "V";
		}

		private String formatActionHuman(String raw) {
			if (raw == null || raw.isEmpty()) return "Не назначено";
			if (raw.startsWith("CMD:")) return "Команда " + raw.substring(4);
			if (raw.startsWith("MOD:")) return "Модуль: " + raw.substring(4);
			if (raw.equals("SWAP:1")) return "Свап: Копьё + Рука";
			if (raw.equals("SWAP:0")) return "Свап: Булава + Меч";
			return raw;
		}

		private List<ModuleCard> getCategoryCards(int cat) {
			List<ModuleCard> list = new ArrayList<>();
			switch (cat) {
				case 0 -> {
					list.add(new ModuleCard("Килл-эффект", "Эффект при убийстве", () -> switch (killEffectMode) {
						case 2 -> "Копьё";
						case 3 -> "Салют";
						default -> "Молот Тора";
					}, () -> killEffectEnabled, () -> killEffectEnabled = !killEffectEnabled, () -> killEffectMode = (killEffectMode % 3) + 1));

					list.add(new ModuleCard("Hit Aura", "Вихрь при ударе", () -> switch (hitAuraMode) {
						case 1 -> "Жёлтый";
						case 2 -> "Радуга";
						case 3 -> "Чёрный";
						default -> "В цвет GUI";
					}, () -> hitAuraEnabled, () -> hitAuraEnabled = !hitAuraEnabled, () -> hitAuraMode = (hitAuraMode + 1) % 4));

					list.add(new ModuleCard("Таймер хитов", "Серия попаданий (сек)", () -> "Combo", () -> hitCounterEnabled, () -> hitCounterEnabled = !hitCounterEnabled, null));
					list.add(new ModuleCard("Партиклы удара", "Искры при атаке", () -> switch (particleStyle) {
						case 1 -> "Магия";
						case 2 -> "Сердечки";
						default -> "Звёзды";
					}, () -> hitParticlesEnabled, () -> hitParticlesEnabled = !hitParticlesEnabled, () -> particleStyle = (particleStyle + 1) % 3));
					list.add(new ModuleCard("Звук крита", "Приятный звук крита", () -> switch (critSoundMode) {
						case 2 -> "Аметист";
						case 3 -> "Опыт";
						default -> "Колокол";
					}, () -> critSoundEnabled, () -> critSoundEnabled = !critSoundEnabled, () -> critSoundMode = (critSoundMode % 3) + 1));
					list.add(new ModuleCard("Хитмаркер", "Отметка на прицеле", () -> "Крестик", () -> hitMarkerEnabled, () -> hitMarkerEnabled = !hitMarkerEnabled, null));
				}
				case 1 -> {
					list.add(new ModuleCard("China Hat", "Китайская шляпа (F5)", () -> chinaHatMode == 1 ? "Радуга" : "В цвет GUI", () -> chinaHatEnabled, () -> chinaHatEnabled = !chinaHatEnabled, () -> chinaHatMode = (chinaHatMode + 1) % 2));
					list.add(new ModuleCard("Сетка блоков", "Неоновая сетка на земле", () -> "RunTime", () -> blockGridEnabled, () -> blockGridEnabled = !blockGridEnabled, null));
					list.add(new ModuleCard("Эффект сундука", "Кольца при луте сундука", () -> "Изумруд", () -> chestFxEnabled, () -> chestFxEnabled = !chestFxEnabled, null));
					list.add(new ModuleCard("Jump Circles", "Круги при прыжке", () -> "Неон", () -> jumpCirclesEnabled, () -> jumpCirclesEnabled = !jumpCirclesEnabled, null));
					list.add(new ModuleCard("Player Trails", "След при движении", () -> "Линия", () -> trailsEnabled, () -> trailsEnabled = !trailsEnabled, null));
					list.add(new ModuleCard("Full Bright", "Яркость в темноте", () -> "Макс", () -> fullBrightEnabled, () -> fullBrightEnabled = !fullBrightEnabled, null));
					list.add(new ModuleCard("No Hurt Cam", "Без тряски при уроне", () -> "PvP", () -> noHurtCamEnabled, () -> noHurtCamEnabled = !noHurtCamEnabled, null));
					list.add(new ModuleCard("FPS Boost", "Отключает облака", () -> "+FPS", () -> fpsBoostEnabled, () -> fpsBoostEnabled = !fpsBoostEnabled, null));
				}
				case 2 -> {
					list.add(new ModuleCard("Приятное небо", "Время суток неба", () -> switch (skyMode) {
						case 2 -> "Ночь";
						case 3 -> "День";
						default -> "Закат";
					}, () -> customSkyEnabled, () -> customSkyEnabled = !customSkyEnabled, () -> skyMode = (skyMode % 3) + 1));
					list.add(new ModuleCard("Без погоды", "Убирает дождь и снег", () -> "Чисто", () -> noWeatherEnabled, () -> noWeatherEnabled = !noWeatherEnabled, null));
					list.add(new ModuleCard("Auto Sprint", "Автоматический бег", () -> "Вперёд", () -> autoSprintEnabled, () -> autoSprintEnabled = !autoSprintEnabled, null));
				}
				case 3 -> {
					list.add(new ModuleCard("Rostvisual", "Название сверху экрана", () -> "Бренд", () -> watermarkEnabled, () -> watermarkEnabled = !watermarkEnabled, null));
					list.add(new ModuleCard("Таймер зелий", "Список баффов слева", () -> "Зелья", () -> potionHudEnabled, () -> potionHudEnabled = !potionHudEnabled, null));
					list.add(new ModuleCard("Target HUD", "Плашка со скином цели", () -> "Aura", () -> targetHudEnabled, () -> targetHudEnabled = !targetHudEnabled, null));
					list.add(new ModuleCard("Моё HP сверху", "Здоровье под боссбаром", () -> "Центр", () -> topHpEnabled, () -> topHpEnabled = !topHpEnabled, null));
					list.add(new ModuleCard("Keystrokes", "Клавиши WASD на экране", () -> "Мини", () -> keystrokesEnabled, () -> keystrokesEnabled = !keystrokesEnabled, null));
				}
				default -> {
					list.add(new ModuleCard("Фиолетовый неон", "Фирменный стиль", () -> "Violet", () -> hudTheme == 0, () -> hudTheme = 0, null));
					list.add(new ModuleCard("Голубой киберпанк", "Холодный неон", () -> "Cyan", () -> hudTheme == 1, () -> hudTheme = 1, null));
					list.add(new ModuleCard("Малиновый закат", "Яркий розовый", () -> "Crimson", () -> hudTheme == 2, () -> hudTheme = 2, null));
					list.add(new ModuleCard("Золотой премиум", "Тёплый золотой", () -> "Gold", () -> hudTheme == 3, () -> hudTheme = 3, null));
				}
			}
			return list;
		}

		private List<ModuleCard> getVisibleCards() {
			if (searchQuery.isEmpty()) return getCategoryCards(category);
			List<ModuleCard> res = new ArrayList<>();
			String q = searchQuery.toLowerCase(Locale.ROOT);
			for (int c : new int[]{0, 1, 2, 3, 5}) {
				for (ModuleCard card : getCategoryCards(c)) {
					if (card.name.toLowerCase(Locale.ROOT).contains(q) || card.desc.toLowerCase(Locale.ROOT).contains(q)) {
						res.add(card);
					}
				}
			}
			return res;
		}
			private void drawRoundedRect(DrawContext ctx, int x, int y, int w, int h, int r, int color) {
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

		@Override
		public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
			context.fill(0, 0, this.width, this.height, 0x3A08080D);
		}

		@Override
		public void render(DrawContext context, int mouseX, int mouseY, float delta) {
			this.renderBackground(context, mouseX, mouseY, delta);

			int winW = Math.min(580, this.width - 20);
			int winH = Math.min(265, this.height - 20);
			int wx = (this.width - winW) / 2;
			int wy = (this.height - winH) / 2;
			int sideW = 122;
			int accent = getAccentColor();

			drawRoundedRect(context, wx, wy, winW, winH, 10, 0xF214131A);
			drawRoundedRect(context, wx, wy, sideW, winH, 10, 0xFF191821);
			context.fill(wx + sideW - 6, wy, wx + sideW, wy + winH, 0xFF191821);

			drawRoundedRect(context, wx + 10, wy + 10, 18, 18, 5, accent);
			context.drawText(this.textRenderer, "R", wx + 16, wy + 15, 0xFFFFFFFF, false);
			context.drawText(this.textRenderer, "Rostvisual", wx + 33, wy + 15, 0xFFFFFFFF, false);

			List<String> catIcons = List.of("⚔", "✦", "☀", "▣", "⌨", "◈");
			List<String> catNames = List.of("Бой", "Визуал", "Мир", "HUD", "Бинды", "Тема GUI");
			for (int i = 0; i < catNames.size(); i++) {
				int cy = wy + 40 + i * 26;
				boolean active = (category == i && searchQuery.isEmpty());
				if (active) {
					drawRoundedRect(context, wx + 8, cy, sideW - 16, 21, 6, getAccentSoftColor());
					context.fill(wx + 8, cy + 4, wx + 10, cy + 17, accent);
				}
				context.drawText(this.textRenderer, catIcons.get(i), wx + 15, cy + 7, active ? accent : 0xFF6E6D7C, false);
				context.drawText(this.textRenderer, catNames.get(i), wx + 29, cy + 7, active ? 0xFFFFFFFF : 0xFF8C8B9B, false);

				String cnt = (i == 4) ? String.valueOf(keyBindingsMap.size()) : String.valueOf(getCategoryCards(i).size());
				int cw = this.textRenderer.getWidth(cnt);
				context.drawText(this.textRenderer, cnt, wx + sideW - 14 - cw, cy + 7, active ? getSecondaryTextColor() : 0xFF565564, false);
			}

			drawRoundedRect(context, wx + 8, wy + winH - 28, sideW - 16, 20, 6, 0xFF131218);
			String playerName = MinecraftClient.getInstance().getSession().getUsername();
			if (playerName.length() > 11) playerName = playerName.substring(0, 11);
			context.drawText(this.textRenderer, "● " + playerName, wx + 14, wy + winH - 22, 0xFFB0AFBE, false);

			int mainX = wx + sideW + 12;
			int mainW = winW - sideW - 24;

			drawRoundedRect(context, mainX, wy + 10, mainW - 26, 20, 6, 0xFF1D1C26);
			String searchLabel = searchQuery.isEmpty() ? "⌕ Поиск модулей..." : "⌕ " + searchQuery + "_";
			context.drawText(this.textRenderer, searchLabel, mainX + 8, wy + 16, searchQuery.isEmpty() ? 0xFF666575 : 0xFFFFFFFF, false);

			drawRoundedRect(context, wx + winW - 30, wy + 10, 20, 20, 6, 0xFF1D1C26);
			context.drawText(this.textRenderer, "✕", wx + winW - 23, wy + 16, 0xFF9B9AA8, false);

			if (category == 4 && searchQuery.isEmpty()) {
				renderKeyboardBindsTab(context, mainX, wy + 36, mainW, winH - 44, accent);
				return;
			}

			List<ModuleCard> cards = getVisibleCards();
			int gapX = 10;
			int gapY = 9;
			int cardW = (mainW - gapX) / 2;
			int cardH = 44;

			for (int i = 0; i < cards.size(); i++) {
				ModuleCard c = cards.get(i);
				int col = i % 2;
				int row = i / 2;
				int cx = mainX + col * (cardW + gapX);
				int cy = wy + 40 + row * (cardH + gapY);
				if (cy + cardH > wy + winH - 8) break;

				boolean on = c.enabled().get();
				drawRoundedRect(context, cx, cy, cardW, cardH, 8, on ? 0xFF1E1D28 : 0xFF181720);

				context.drawText(this.textRenderer, c.name(), cx + 11, cy + 9, on ? 0xFFFFFFFF : 0xFF7B7A8A, false);
				context.drawText(this.textRenderer, c.desc(), cx + 11, cy + 21, on ? 0xFF9D9CAC : 0xFF525160, false);

				int swW = 28;
				int swH = 14;
				int sx = cx + cardW - swW - 10;
				int sy = cy + 9;
				drawRoundedRect(context, sx, sy, swW, swH, 7, on ? accent : 0xFF2B2A36);
				int knobX = on ? (sx + swW - 12) : (sx + 2);
				drawRoundedRect(context, knobX, sy + 2, 10, 10, 5, on ? 0xFFFFFFFF : 0xFF5D5C6C);

				String mode = c.mode().get();
				if (!mode.isEmpty()) {
					int mw = this.textRenderer.getWidth(mode) + 10;
					int mx = cx + cardW - mw - 10;
					int my = cy + 26;
					drawRoundedRect(context, mx, my, mw, 13, 4, on ? getAccentSoftColor() : 0xFF21202B);
					context.drawText(this.textRenderer, mode, mx + 5, my + 3, on ? getSecondaryTextColor() : 0xFF666575, false);
				}
			}
		}

		private void renderKeyboardBindsTab(DrawContext ctx, int x, int y, int w, int h, int accent) {
			drawRoundedRect(ctx, x, y, w, 128, 8, 0xFF191822);

			int keyGap = 3;
			int keyH = 17;

			for (int r = 0; r < KB_LABELS.length; r++) {
				int cols = KB_LABELS[r].length;
				int ky = y + 5 + r * (keyH + 3);
				int rowInnerW = w - 12;

				if (r == 5) {
					List<Integer> widths = List.of(46, 46, rowInnerW - 100);
					int curX = x + 6;
					for (int c = 0; c < 3; c++) {
						int kw = widths.get(c);
						drawSingleKey(ctx, curX, ky, kw, keyH, KB_LABELS[r][c], KB_CODES[r][c], accent);
						curX += kw + keyGap;
					}
				} else {
					int kw = (rowInnerW - keyGap * (cols - 1)) / cols;
					int totalW = kw * cols + keyGap * (cols - 1);
					int startX = x + (w - totalW) / 2;
					for (int c = 0; c < cols; c++) {
						int kx = startX + c * (kw + keyGap);
						drawSingleKey(ctx, kx, ky, kw, keyH, KB_LABELS[r][c], KB_CODES[r][c], accent);
					}
				}
			}

			int py = y + 133;
			int ph = h - 133;
			drawRoundedRect(ctx, x, py, w, ph, 8, 0xFF191822);

			String keyTitle = "Клавиша " + getSelectedKeyLabel() + " -> " + formatActionHuman(keyBindingsMap.get(selectedKeyCode));
			ctx.drawText(this.textRenderer, keyTitle, x + 10, py + 7, 0xFFFFFFFF, false);

			List<String> types = List.of("Команда", "Модуль", "Автосвап");
			int tx = x + 10;
			int ty = py + 21;
			for (int i = 0; i < types.size(); i++) {
				int tw = this.textRenderer.getWidth(types.get(i)) + 12;
				boolean active = (actionType == i);
				drawRoundedRect(ctx, tx, ty, tw, 16, 5, active ? accent : 0xFF23222E);
				ctx.drawText(this.textRenderer, types.get(i), tx + 6, ty + 4, active ? 0xFFFFFFFF : 0xFF9D9CAC, false);
				tx += tw + 5;
			}

			int valY = py + 41;
			int valW = w - 122;
			drawRoundedRect(ctx, x + 10, valY, valW, 19, 5, 0xFF131218);

			if (actionType == 0) {
				String disp = typingCommand ? (cmdInput + "_") : cmdInput;
				ctx.drawText(this.textRenderer, "Команда: " + disp, x + 15, valY + 6, typingCommand ? 0xFFFFFFFF : getSecondaryTextColor(), false);
			} else if (actionType == 1) {
				ctx.drawText(this.textRenderer, "Модуль: " + ALL_MODULES[moduleIndex], x + 15, valY + 6, getSecondaryTextColor(), false);
			} else {
				String swapName = (swapIndex == 1) ? "Копьё + Рука" : "Булава + Меч";
				ctx.drawText(this.textRenderer, "Свап: " + swapName, x + 15, valY + 6, getSecondaryTextColor(), false);
			}

			int saveX = x + w - 106;
			drawRoundedRect(ctx, saveX, valY, 52, 19, 5, accent);
			ctx.drawText(this.textRenderer, "Готово", saveX + 9, valY + 6, 0xFFFFFFFF, false);

			int delX = x + w - 50;
			drawRoundedRect(ctx, delX, valY, 40, 19, 5, 0xFF2B2A36);
			ctx.drawText(this.textRenderer, "Сброс", delX + 5, valY + 6, 0xFFFF6B8B, false);
		}

		private void drawSingleKey(DrawContext ctx, int kx, int ky, int kw, int kh, String lbl, int code, int accent) {
			boolean selected = (code == selectedKeyCode);
			boolean hasBind = keyBindingsMap.containsKey(code);
			int bg = selected ? accent : (hasBind ? 0xFF2A2738 : 0xFF21202B);
			drawRoundedRect(ctx, kx, ky, kw, kh, 3, bg);

			if (hasBind && !selected) {
				ctx.fill(kx + 3, ky + kh - 2, kx + kw - 3, ky + kh - 1, accent);
			}
			int lw = this.textRenderer.getWidth(lbl);
			ctx.drawText(this.textRenderer, lbl, kx + (kw - lw) / 2, ky + 5,
					selected ? 0xFFFFFFFF : (hasBind ? getSecondaryTextColor() : 0xFFB0AFBE), false);
		}
		@Override
		public boolean mouseClicked(Click click, boolean doubled) {
			double mouseX = click.x();
			double mouseY = click.y();

			int winW = Math.min(580, this.width - 20);
			int winH = Math.min(265, this.height - 20);
			int wx = (this.width - winW) / 2;
			int wy = (this.height - winH) / 2;
			int sideW = 122;

			if (mouseX < wx || mouseX > wx + winW || mouseY < wy || mouseY > wy + winH
					|| (mouseX >= wx + winW - 32 && mouseY <= wy + 32)) {
				this.close();
				return true;
			}

			for (int i = 0; i < 6; i++) {
				int cy = wy + 40 + i * 26;
				if (mouseX >= wx + 6 && mouseX <= wx + sideW - 6 && mouseY >= cy && mouseY <= cy + 21) {
					category = i;
					searchQuery = "";
					typingCommand = false;
					if (category == 4) syncEditorFromSelectedKey();
					return true;
				}
			}

			int mainX = wx + sideW + 12;
			int mainW = winW - sideW - 24;

			if (category == 4 && searchQuery.isEmpty()) {
				return handleKeyboardTabClick(mouseX, mouseY, mainX, wy + 36, mainW, winH - 44);
			}

			int gapX = 10;
			int gapY = 9;
			int cardW = (mainW - gapX) / 2;
			int cardH = 44;

			List<ModuleCard> cards = getVisibleCards();
			for (int i = 0; i < cards.size(); i++) {
				ModuleCard c = cards.get(i);
				int col = i % 2;
				int row = i / 2;
				int cx = mainX + col * (cardW + gapX);
				int cy = wy + 40 + row * (cardH + gapY);

				if (mouseX >= cx && mouseX <= cx + cardW && mouseY >= cy && mouseY <= cy + cardH) {
					if (c.cycle() != null && mouseY >= cy + 23 && mouseX >= cx + cardW - 75) {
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

		private boolean handleKeyboardTabClick(double mouseX, double mouseY, int x, int y, int w, int h) {
			int keyGap = 3;
			int keyH = 17;

			for (int r = 0; r < KB_LABELS.length; r++) {
				int cols = KB_LABELS[r].length;
				int ky = y + 5 + r * (keyH + 3);
				int rowInnerW = w - 12;

				if (r == 5) {
					List<Integer> widths = List.of(46, 46, rowInnerW - 100);
					int curX = x + 6;
					for (int c = 0; c < 3; c++) {
						int kw = widths.get(c);
						if (mouseX >= curX && mouseX <= curX + kw && mouseY >= ky && mouseY <= ky + keyH) {
							selectedKeyCode = KB_CODES[r][c];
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
							selectedKeyCode = KB_CODES[r][c];
							typingCommand = false;
							syncEditorFromSelectedKey();
							return true;
						}
					}
				}
			}

			int py = y + 133;
			List<String> types = List.of("Команда", "Модуль", "Автосвап");
			int tx = x + 10;
			int ty = py + 21;
			for (int i = 0; i < types.size(); i++) {
				int tw = this.textRenderer.getWidth(types.get(i)) + 12;
				if (mouseX >= tx && mouseX <= tx + tw && mouseY >= ty && mouseY <= ty + 16) {
					actionType = i;
					typingCommand = (i == 0);
					return true;
				}
				tx += tw + 5;
			}

			int valY = py + 41;
			int valW = w - 122;
			if (mouseX >= x + 10 && mouseX <= x + 10 + valW && mouseY >= valY && mouseY <= valY + 19) {
				if (actionType == 0) typingCommand = !typingCommand;
				else if (actionType == 1) moduleIndex = (moduleIndex + 1) % ALL_MODULES.length;
				else swapIndex = (swapIndex + 1) % 2;
				return true;
			}

			int saveX = x + w - 106;
			if (mouseX >= saveX && mouseX <= saveX + 52 && mouseY >= valY && mouseY <= valY + 19) {
				typingCommand = false;
				if (actionType == 0) {
					if (!cmdInput.isBlank()) keyBindingsMap.put(selectedKeyCode, "CMD:" + cmdInput.trim());
				} else if (actionType == 1) {
					keyBindingsMap.put(selectedKeyCode, "MOD:" + ALL_MODULES[moduleIndex]);
				} else {
					keyBindingsMap.put(selectedKeyCode, "SWAP:" + swapIndex);
				}
				saveConfig();
				return true;
			}

			int delX = x + w - 50;
			if (mouseX >= delX && mouseX <= delX + 40 && mouseY >= valY && mouseY <= valY + 19) {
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

			if (category == 4 && typingCommand) {
				if (cmdInput.length() < 32) cmdInput += s;
				return true;
			}
			if (category != 4 && searchQuery.length() < 16) {
				searchQuery += s;
				return true;
			}
			return super.charTyped(input);
		}

		@Override
		public boolean keyPressed(net.minecraft.client.input.KeyInput input) {
			int key = input.key();
			if (category == 4 && typingCommand) {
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
			if (category != 4 && key == GLFW.GLFW_KEY_BACKSPACE && !searchQuery.isEmpty()) {
				searchQuery = searchQuery.substring(0, searchQuery.length() - 1);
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
