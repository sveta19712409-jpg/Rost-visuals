package com.rost.visuals;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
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
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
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
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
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
	public static boolean handsEnabled = false;
	public static int handsMode = 0;
	public static boolean chinaHatEnabled = true;
	public static int chinaHatMode = 0;
	public static boolean hitAuraEnabled = false;
	public static int hitAuraMode = 0;
	public static boolean killEffectEnabled = false;
	public static int killEffectMode = 1;
	public static boolean totemEffectEnabled = true;
	public static int totemEffectMode = 0;
	public static boolean fallDamageEnabled = true;
	public static boolean hitColorEnabled = false;
	public static boolean hitParticlesEnabled = false;
	public static int particleStyle = 0;
	public static boolean jumpCirclesEnabled = false;
	public static boolean blockGridEnabled = false;
	public static boolean chestFxEnabled = false;
	public static boolean trailsEnabled = false;
	public static boolean customCrosshairEnabled = false;
	public static boolean noHurtCamEnabled = false;

	public static boolean watermarkEnabled = true;
	public static int wmX = -1, wmY = 26;
	public static boolean targetHudEnabled = true;
	public static int thudX = 12, thudY = -1;
	public static boolean potionHudEnabled = true;
	public static int potX = -1, potY = -1;
	public static boolean keybindsHudEnabled = true;
	public static int kbX = 10, kbY = 28;
	public static boolean deathWaypointEnabled = true;
	public static boolean topHpEnabled = false;
	public static boolean keystrokesEnabled = false;

	public static boolean critSoundEnabled = false;
	public static int critSoundMode = 1;
	public static boolean fullBrightEnabled = false;
	public static boolean customSkyEnabled = false;
	public static int skyMode = 1;
	public static boolean noWeatherEnabled = false;
	public static boolean autoSprintEnabled = false;
	public static boolean autoFishEnabled = false;
	public static boolean fpsBoostEnabled = false;

	public static int hudTheme = 5;
	public static boolean glassBlur = true;

	public static final Map<Integer, String> keyBindingsMap = new HashMap<>();
	private static final Set<Integer> pressedKeysCache = new HashSet<>();

	private static LivingEntity currentTarget = null;
	private static long lastTargetTime = 0L;
	private static float animatedHealth = 20.0f;
	private static KeyBinding menuKey;

	private static boolean wasOnGround = true;

	private static boolean effectActive = false;
	private static int activeEffectType = 0;
	private static double effX, effY, effZ;
	private static int effTicks = 0;

	private static LivingEntity auraTarget = null;
	private static int auraTicks = 0;

	private static LivingEntity totemTarget = null;
	private static int totemTicks = 0;

	private static double chestFxX, chestFxY, chestFxZ;
	private static int chestFxTicks = 0;

	private static double lastTrailX = Double.NaN, lastTrailY = Double.NaN, lastTrailZ = Double.NaN;

	private static double deathX = Double.NaN, deathY = Double.NaN, deathZ = Double.NaN;
	private static boolean wasDead = false;
	private static int autoFishCooldown = 0;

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
					client.send(() -> client.setScreen(new PulseStyleScreen()));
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

				WorldRenderEvents.END_MAIN.register(context -> {
			MinecraftClient client = MinecraftClient.getInstance();
			if (!chinaHatEnabled || client.player == null || client.options.getPerspective().isFirstPerson()) return;
			if (context.matrices() == null || context.consumers() == null) return;

			MatrixStack matrices = context.matrices();
			Vec3d cam = client.gameRenderer.getCamera().getCameraPos();
					
			float tickDelta = client.getRenderTickCounter().getTickProgress(true);

			double px = MathHelper.lerp(tickDelta, client.player.lastRenderX, client.player.getX()) - cam.x;
			double py = MathHelper.lerp(tickDelta, client.player.lastRenderY, client.player.getY()) + client.player.getHeight() + 0.04 - cam.y;
			double pz = MathHelper.lerp(tickDelta, client.player.lastRenderZ, client.player.getZ()) - cam.z;

			matrices.push();
			matrices.translate(px, py, pz);
			Matrix4f mat = matrices.peek().getPositionMatrix();

			int baseRgb = getAccentColor() & 0x00FFFFFF;
			int rTop = (baseRgb >> 16) & 0xFF;
			int gTop = (baseRgb >> 8) & 0xFF;
			int bTop = baseRgb & 0xFF;

			VertexConsumer lines = context.consumers().getBuffer(RenderLayers.lines());
			int segments = 64;
			float radius = 0.64f;
			float height = 0.36f;

			for (int i = 0; i < segments; i++) {
				double a1 = (Math.PI * 2.0 * i) / segments;
				double a2 = (Math.PI * 2.0 * (i + 1)) / segments;

				int rgb = baseRgb;
				if (chinaHatMode == 1) {
					float hue = (float) (((System.currentTimeMillis() % 2500L) / 2500.0) + (i / (double) segments)) % 1.0f;
					rgb = Color.HSBtoRGB(hue, 0.90f, 1.0f) & 0x00FFFFFF;
				}
				int cr = (rgb >> 16) & 0xFF;
				int cg = (rgb >> 8) & 0xFF;
				int cb = rgb & 0xFF;

				float x1 = (float) (Math.cos(a1) * radius);
				float z1 = (float) (Math.sin(a1) * radius);
				float x2 = (float) (Math.cos(a2) * radius);
				float z2 = (float) (Math.sin(a2) * radius);

				lines.vertex(mat, x1, 0.0f, z1).color(cr, cg, cb, 255).normal(0, 1, 0);
				lines.vertex(mat, x2, 0.0f, z2).color(cr, cg, cb, 255).normal(0, 1, 0);

				lines.vertex(mat, 0.0f, height, 0.0f).color(rTop, gTop, bTop, 200).normal(0, 1, 0);
				lines.vertex(mat, x1, 0.0f, z1).color(cr, cg, cb, 200).normal(0, 1, 0);
			}
			matrices.pop();
		});
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (menuKey.wasPressed()) {
				client.setScreen(new PulseStyleScreen());
			}
			if (client.player == null || client.world == null) return;

			if (client.player.isDead() || client.player.getHealth() <= 0.0f) {
				if (!wasDead) {
					deathX = client.player.getX();
					deathY = client.player.getY();
					deathZ = client.player.getZ();
					wasDead = true;
				}
			} else {
				wasDead = false;
			}

			if (autoFishEnabled) {
				if (autoFishCooldown > 0) autoFishCooldown--;
				if (client.player.fishHook != null && autoFishCooldown == 0 && client.interactionManager != null) {
					if (client.player.fishHook.getVelocity().y < -0.08 && client.player.fishHook.isTouchingWater()) {
						client.interactionManager.interactItem(client.player, Hand.MAIN_HAND);
						autoFishCooldown = 25;
					}
				}
			}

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

			if (trailsEnabled) {
				double px = client.player.getX();
				double py = client.player.getY() + 0.16;
				double pz = client.player.getZ();
				if (!Double.isNaN(lastTrailX)) {
					double dist = Math.hypot(px - lastTrailX, pz - lastTrailZ);
					int steps = Math.max(3, (int) (dist * 10));
					if (dist > 0.02 && dist < 3.0) {
						DustParticleEffect trailDust = new DustParticleEffect(0xFF000000 | (getAccentColor() & 0x00FFFFFF), 1.05f);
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

			if (totemEffectEnabled) {
				if (client.player.getHealth() <= 2.0f && client.player.getAbsorptionAmount() >= 4.0f && totemTicks == 0) {
					totemTarget = client.player;
					totemTicks = 24;
				} else if (currentTarget != null && currentTarget.isAlive() && currentTarget.getAbsorptionAmount() >= 4.0f && currentTarget.getHealth() <= 4.0f && totemTicks == 0) {
					totemTarget = currentTarget;
					totemTicks = 24;
				}
			}

			if (totemTarget != null && totemTicks > 0) {
				totemTicks--;
				if (totemTarget.isAlive()) {
					double tx = totemTarget.getX();
					double ty = totemTarget.getY();
					double tz = totemTarget.getZ();
					double p = (24 - totemTicks) / 24.0;
					float yawRad = (float) Math.toRadians(totemTarget.getYaw());

					switch (totemEffectMode) {
						case 1 -> {
							for (int i = 0; i < 10; i++) {
								double ang = p * Math.PI * 6.0 + (i * 0.6);
								double rad = 0.55 * (1.0 - p * 0.5);
								client.world.addParticleClient(new DustParticleEffect(0xFF38BDF8, 1.15f), true, true,
										tx + Math.cos(ang) * rad, ty + 0.3 + p * 2.2, tz + Math.sin(ang) * rad, 0, 0.08, 0);
							}
						}
						case 2 -> {
							double rad = 0.4 + p * 1.8;
							for (int i = 0; i < 24; i++) {
								double ang = (Math.PI * 2.0 * i) / 24.0;
								client.world.addParticleClient(new DustParticleEffect(0xFFF43F5E, 1.1f), true, true,
										tx + Math.cos(ang) * rad, ty + 0.15, tz + Math.sin(ang) * rad, 0, 0.02, 0);
							}
						}
						case 3 -> {
							for (int i = 0; i < 12; i++) {
								double ang = p * Math.PI * 5.0 + (Math.PI * 2.0 * i) / 12.0;
								int col = (i % 2 == 0) ? 0xFFA855F7 : 0xFF22C55E;
								client.world.addParticleClient(new DustParticleEffect(col, 1.15f), true, true,
										tx + Math.cos(ang) * 0.85, ty + 0.2 + p * 1.9, tz + Math.sin(ang) * 0.85, 0, 0.04, 0);
							}
						}
						case 4 -> {
							for (int i = 0; i < 14; i++) {
								double ox = (client.world.random.nextDouble() - 0.5) * 1.5;
								double oy = client.world.random.nextDouble() * 2.0;
								double oz = (client.world.random.nextDouble() - 0.5) * 1.5;
								int col = (i % 2 == 0) ? 0xFF00F5D4 : 0xFFFF006E;
								client.world.addParticleClient(new DustParticleEffect(col, 1.25f), true, true, tx + ox, ty + oy, tz + oz, 0, 0, 0);
							}
						}
						default -> {
							double backX = -Math.sin(yawRad) * -0.35;
							double backZ = Math.cos(yawRad) * -0.35;
							double rightX = Math.cos(yawRad);
							double rightZ = Math.sin(yawRad);
							for (int side : List.of(-1, 1)) {
								for (int w = 1; w <= 8; w++) {
									double span = w * 0.22;
									double lift = Math.sin(w * 0.35 + p * 3.0) * 0.45 + p * 0.8;
									double wx = tx + backX + rightX * side * span;
									double wy = ty + 0.9 + lift;
									double wz = tz + backZ + rightZ * side * span;
									int fireCol = (w % 2 == 0) ? 0xFFFF6B00 : 0xFFFFD000;
									client.world.addParticleClient(new DustParticleEffect(fireCol, 1.2f), true, true, wx, wy, wz, 0, 0.05, 0);
								}
							}
						}
					}
				} else {
					totemTarget = null;
				}
			}

			if (fallDamageEnabled && client.player.fallDistance > 3.0f && !client.player.isOnGround()) {
				BlockPos groundPos = client.player.getBlockPos();
				while (groundPos.getY() > client.world.getBottomY() && client.world.getBlockState(groundPos).isAir()) {
					groundPos = groundPos.down();
				}
				double gy = groundPos.getY() + 1.03;
				float dmg = (float) Math.max(0.0, client.player.fallDistance - 3.0);
				int ringCol = (dmg >= client.player.getHealth()) ? 0xFFFF2E4C : (dmg > 6.0f ? 0xFFFACC15 : 0xFF22C55E);
				DustParticleEffect ringDust = new DustParticleEffect(ringCol, 0.95f);
				for (int i = 0; i < 20; i++) {
					double ang = (Math.PI * 2.0 * i) / 20.0;
					client.world.addParticleClient(ringDust, true, true,
							client.player.getX() + Math.cos(ang) * 0.65, gy, client.player.getZ() + Math.sin(ang) * 0.65, 0, 0, 0);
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

				if (hitAuraEnabled) {
					auraTarget = living;
					auraTicks = 8;
				}

				if (hitColorEnabled) {
					DustParticleEffect hitTint = new DustParticleEffect(0xFF000000 | (getAccentColor() & 0x00FFFFFF), 1.4f);
					for (int i = 0; i < 12; i++) {
						double ox = (world.random.nextDouble() - 0.5) * 0.8;
						double oy = world.random.nextDouble() * living.getHeight();
						double oz = (world.random.nextDouble() - 0.5) * 0.8;
						world.addParticleClient(hitTint, true, true, living.getX() + ox, living.getY() + oy, living.getZ() + oz, 0, 0.02, 0);
					}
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
			case "Custom Hand" -> handsEnabled = !handsEnabled;
			case "China Hat" -> chinaHatEnabled = !chinaHatEnabled;
			case "Hit Aura" -> hitAuraEnabled = !hitAuraEnabled;
			case "Kill Effect" -> killEffectEnabled = !killEffectEnabled;
			case "Totem Effect" -> totemEffectEnabled = !totemEffectEnabled;
			case "Fall Damage" -> fallDamageEnabled = !fallDamageEnabled;
			case "Hit Color" -> hitColorEnabled = !hitColorEnabled;
			case "Particles" -> hitParticlesEnabled = !hitParticlesEnabled;
			case "Jump Circles" -> jumpCirclesEnabled = !jumpCirclesEnabled;
			case "Player Trails" -> trailsEnabled = !trailsEnabled;
			case "Block Grid" -> blockGridEnabled = !blockGridEnabled;
			case "Chest Aura" -> chestFxEnabled = !chestFxEnabled;
			case "Crosshair" -> customCrosshairEnabled = !customCrosshairEnabled;
			case "Render Tweaks" -> noHurtCamEnabled = !noHurtCamEnabled;
			case "Watermark" -> watermarkEnabled = !watermarkEnabled;
			case "Target HUD" -> targetHudEnabled = !targetHudEnabled;
			case "Potions" -> potionHudEnabled = !potionHudEnabled;
			case "Keybinds List" -> keybindsHudEnabled = !keybindsHudEnabled;
			case "Death Waypoint" -> deathWaypointEnabled = !deathWaypointEnabled;
			case "Top HP" -> topHpEnabled = !topHpEnabled;
			case "Keystrokes" -> keystrokesEnabled = !keystrokesEnabled;
			case "Crit Sound" -> critSoundEnabled = !critSoundEnabled;
			case "Full Bright" -> fullBrightEnabled = !fullBrightEnabled;
			case "Custom Sky" -> customSkyEnabled = !customSkyEnabled;
			case "No Weather" -> noWeatherEnabled = !noWeatherEnabled;
			case "Auto Sprint" -> autoSprintEnabled = !autoSprintEnabled;
			case "Auto Fish" -> autoFishEnabled = !autoFishEnabled;
			case "FPS Boost" -> fpsBoostEnabled = !fpsBoostEnabled;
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
			if (client.player != null) client.player.playSound(SoundEvents.ITEM_TRIDENT_THUNDER.value(), 1.0f, 1.15f);
		} else if (killEffectMode == 3) {
			for (int i = 0; i < 35; i++) {
				double vx = (world.random.nextDouble() - 0.5) * 0.7;
				double vy = world.random.nextDouble() * 0.65 + 0.1;
				double vz = (world.random.nextDouble() - 0.5) * 0.7;
				world.addParticleClient(ParticleTypes.END_ROD, true, true, x, y + 1.0, z, vx, vy, vz);
			}
			if (client.player != null) client.player.playSound(SoundEvents.ENTITY_FIREWORK_ROCKET_BLAST, 1.0f, 1.2f);
		} else if (killEffectMode == 4) {
			for (int i = 0; i < 40; i++) {
				double ox = (world.random.nextDouble() - 0.5) * 1.1;
				double oy = world.random.nextDouble() * 2.1;
				double oz = (world.random.nextDouble() - 0.5) * 1.1;
				world.addParticleClient(ParticleTypes.FLAME, true, true, x + ox, y + oy, z + oz, 0, 0.14, 0);
				world.addParticleClient(ParticleTypes.LARGE_SMOKE, true, true, x + ox, y + oy, z + oz, 0, 0.08, 0);
			}
			if (client.player != null) client.player.playSound(SoundEvents.ENTITY_BLAZE_SHOOT, 1.0f, 0.9f);
		} else if (killEffectMode == 5) {
			for (int i = 0; i < 40; i++) {
				double ox = (world.random.nextDouble() - 0.5) * 1.2;
				double oy = world.random.nextDouble() * 2.0;
				double oz = (world.random.nextDouble() - 0.5) * 1.2;
				world.addParticleClient(new DustParticleEffect(0xFF7DD3FC, 1.3f), true, true, x + ox, y + oy, z + oz, 0, 0.03, 0);
				world.addParticleClient(ParticleTypes.SNOWFLAKE, true, true, x + ox, y + oy, z + oz, 0, 0.05, 0);
			}
			if (client.player != null) client.player.playSound(SoundEvents.BLOCK_GLASS_BREAK, 1.0f, 1.3f);
		} else if (killEffectMode == 6) {
			for (int i = 0; i < 45; i++) {
				double ang = (Math.PI * 2.0 * i) / 45.0;
				double rad = 1.4;
				int col = (i % 2 == 0) ? 0xFF7C3AED : 0xFF111118;
				world.addParticleClient(new DustParticleEffect(col, 1.3f), true, true,
						x + Math.cos(ang) * rad, y + 1.0, z + Math.sin(ang) * rad, -Math.cos(ang) * 0.12, 0, -Math.sin(ang) * 0.12);
			}
			if (client.player != null) client.player.playSound(SoundEvents.ENTITY_ENDERMAN_TELEPORT, 1.0f, 0.7f);
		}
	}

	public static int getAccentColor() {
		return switch (hudTheme) {
			case 1 -> 0xFF00D4FF;
			case 2 -> 0xFF22C55E;
			case 3 -> 0xFFFACC15;
			case 4 -> 0xFF10B981;
			case 5 -> 0xFFF43F5E;
			case 6 -> 0xFFEC4899;
			case 7 -> 0xFF6366F1;
			case 8 -> 0xFFE2E8F0;
			default -> 0xFF8B5CF6;
		};
	}

	public static int getAccentSoftColor() {
		return (getAccentColor() & 0x00FFFFFF) | 0x38000000;
	}

	public static int getSecondaryTextColor() {
		return switch (hudTheme) {
			case 1 -> 0xFF9BE8FF;
			case 2 -> 0xFF86EFAC;
			case 3 -> 0xFFFEF08A;
			case 4 -> 0xFF6EE7B7;
			case 5 -> 0xFFFDA4AF;
			case 6 -> 0xFFF9A8D4;
			case 7 -> 0xFFA5B4FC;
			case 8 -> 0xFFFFFFFF;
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

	private static String getKeyShortName(int code) {
		return switch (code) {
			case GLFW.GLFW_KEY_SPACE -> "Space";
			case GLFW.GLFW_KEY_LEFT_SHIFT -> "Shift";
			case GLFW.GLFW_KEY_LEFT_CONTROL -> "Ctrl";
			case GLFW.GLFW_KEY_LEFT_ALT -> "Alt";
			case GLFW.GLFW_KEY_TAB -> "Tab";
			default -> {
				String n = GLFW.glfwGetKeyName(code, 0);
				yield (n != null && !n.isEmpty()) ? n.toUpperCase(Locale.ROOT) : ("K" + code);
			}
		};
	}

	private static String getActionShortLabel(String raw) {
		if (raw == null) return "";
		if (raw.startsWith("CMD:")) return raw.substring(4);
		if (raw.startsWith("MOD:")) return raw.substring(4);
		if (raw.equals("SWAP:1")) return "Копьё+Рука";
		if (raw.equals("SWAP:0")) return "Булава+Меч";
		return raw;
	}
	private void renderHud(DrawContext context, RenderTickCounter tickCounter) {
		MinecraftClient client = MinecraftClient.getInstance();
		if (client.player == null || client.options.hudHidden) return;

		int sw = client.getWindow().getScaledWidth();
		int sh = client.getWindow().getScaledHeight();
		int accent = getAccentColor();
		int bgAlpha = glassBlur ? 0xD9111116 : 0xF5111116;

		if (watermarkEnabled) {
			String nick = client.getSession().getUsername();
			if (nick.length() > 11) nick = nick.substring(0, 11);
			int ping = 0;
			if (client.getNetworkHandler() != null) {
				PlayerListEntry entry = client.getNetworkHandler().getPlayerListEntry(client.player.getUuid());
				if (entry != null) ping = entry.getLatency();
			}
			String pingStr = ping + " ms";
			String fpsStr = client.getCurrentFps() + " FPS";
			String fullStr = "Rostvisual  |  " + nick + "  |  " + pingStr + "  |  " + fpsStr;

			int bh = 18;
			int bw = client.textRenderer.getWidth(fullStr) + 24;
			int bx = (wmX >= 0) ? wmX : (sw - bw - 10);
			int by = wmY;

			drawRoundedRect(context, bx - 1, by - 1, bw + 2, bh + 2, 10, (accent & 0x00FFFFFF) | 0x66000000);
			drawRoundedRect(context, bx, by, bw, bh, 9, bgAlpha);
			drawRoundedRect(context, bx + 6, by + 6, 6, 6, 3, accent);

			int curX = bx + 16;
			context.drawText(client.textRenderer, "Rostvisual", curX, by + 5, accent, false);
			curX += client.textRenderer.getWidth("Rostvisual");
			context.drawText(client.textRenderer, "  |  " + nick + "  |  ", curX, by + 5, 0xFFFFFFFF, false);
			curX += client.textRenderer.getWidth("  |  " + nick + "  |  ");
			context.drawText(client.textRenderer, pingStr + "  |  " + fpsStr, curX, by + 5, 0xFFB0AFBE, false);
		}

		if (deathWaypointEnabled && !Double.isNaN(deathX)) {
			int dist = (int) Math.round(Math.sqrt(
					Math.pow(client.player.getX() - deathX, 2) +
					Math.pow(client.player.getY() - deathY, 2) +
					Math.pow(client.player.getZ() - deathZ, 2)));
			String label = "Метка смерти ";
			String distStr = dist + "м";
			int dw = client.textRenderer.getWidth(label + distStr) + 22;
			int dx = sw / 2 - dw / 2;
			int dy = 26;

			drawRoundedRect(context, dx - 1, dy - 1, dw + 2, 18, 10, (accent & 0x00FFFFFF) | 0x55000000);
			drawRoundedRect(context, dx, dy, dw, 16, 9, bgAlpha);
			drawRoundedRect(context, dx + 6, dy + 5, 6, 6, 3, accent);
			context.drawText(client.textRenderer, label, dx + 15, dy + 4, 0xFFFFFFFF, false);
			context.drawText(client.textRenderer, distStr, dx + 15 + client.textRenderer.getWidth(label), dy + 4, accent, false);
		}

		if (keybindsHudEnabled && !keyBindingsMap.isEmpty()) {
			int kx = kbX;
			int ky = kbY;
			int rows = Math.min(5, keyBindingsMap.size());
			int kw = 108;
			int kh = 20 + rows * 12;

			drawRoundedRect(context, kx - 1, ky - 1, kw + 2, kh + 2, 9, (accent & 0x00FFFFFF) | 0x44000000);
			drawRoundedRect(context, kx, ky, kw, kh, 8, bgAlpha);
			drawRoundedRect(context, kx + 6, ky + 6, 6, 6, 3, accent);
			context.drawText(client.textRenderer, "Keybinds", kx + 15, ky + 5, 0xFFFFFFFF, false);

			int ry = ky + 18;
			int shown = 0;
			for (Map.Entry<Integer, String> entry : keyBindingsMap.entrySet()) {
				if (shown >= 5) break;
				String act = getActionShortLabel(entry.getValue());
				if (act.length() > 10) act = act.substring(0, 10);
				String keyName = getKeyShortName(entry.getKey());
				context.drawText(client.textRenderer, act, kx + 7, ry, 0xFF9A99A8, false);
				int keyW = client.textRenderer.getWidth(keyName);
				context.drawText(client.textRenderer, keyName, kx + kw - 7 - keyW, ry, getSecondaryTextColor(), false);
				ry += 12;
				shown++;
			}
		}

		if (customCrosshairEnabled) {
			int cx = sw / 2;
			int cy = sh / 2;
			context.fill(cx - 1, cy - 1, cx + 1, cy + 1, accent);
			context.fill(cx - 6, cy, cx - 2, cy + 1, 0xFFFFFFFF);
			context.fill(cx + 2, cy, cx + 6, cy + 1, 0xFFFFFFFF);
			context.fill(cx, cy - 6, cx + 1, cy - 2, 0xFFFFFFFF);
			context.fill(cx, cy + 2, cx + 1, cy + 6, 0xFFFFFFFF);
		}

		if (fallDamageEnabled && client.player.fallDistance > 3.0f && !client.player.isOnGround()) {
			float dmg = (float) Math.max(0.0, client.player.fallDistance - 3.0);
			boolean lethal = dmg >= client.player.getHealth();
			String fdStr = lethal
					? String.format("☠ ПАДЕНИЕ: -%.1f HP (СМЕРТЬ)", dmg)
					: String.format("⬇ ПАДЕНИЕ: -%.1f HP", dmg);
			int fdw = client.textRenderer.getWidth(fdStr) + 16;
			int fdx = sw / 2 - fdw / 2;
			int fdy = sh - 56;
			drawRoundedRect(context, fdx, fdy, fdw, 15, 7, 0xE6111116);
			context.drawCenteredTextWithShadow(client.textRenderer, fdStr, sw / 2, fdy + 3, lethal ? 0xFFFF2E4C : 0xFFFACC15);
		}

		if (potionHudEnabled) {
			Collection<StatusEffectInstance> effects = client.player.getStatusEffects();
			if (!effects.isEmpty()) {
				int pw = 122;
				int ph = 20 + effects.size() * 13;
				int px = (potX >= 0) ? potX : (sw - pw - 10);
				int py = (potY >= 0) ? potY : (sh - ph - 36);

				drawRoundedRect(context, px - 1, py - 1, pw + 2, ph + 2, 9, (accent & 0x00FFFFFF) | 0x44000000);
				drawRoundedRect(context, px, py, pw, ph, 8, bgAlpha);
				drawRoundedRect(context, px + 6, py + 6, 6, 6, 3, accent);
				context.drawText(client.textRenderer, "Potions", px + 15, py + 5, 0xFFFFFFFF, false);

				int rowY = py + 18;
				for (StatusEffectInstance eff : effects) {
					int effCol = 0xFF000000 | eff.getEffectType().value().getColor();
					context.fill(px + 6, rowY, px + 8, rowY + 9, effCol);

					String name = eff.getEffectType().value().getName().getString();
					int amp = eff.getAmplifier();
					if (amp == 1) name += " II";
					else if (amp == 2) name += " III";
					else if (amp >= 3) name += " " + (amp + 1);

					int totalSec = eff.getDuration() / 20;
					String timeStr = eff.isInfinite() ? "∞" : (totalSec >= 60 ? (totalSec / 60) + "m" + (totalSec % 60) + "s" : totalSec + "s");

					int tw = client.textRenderer.getWidth(timeStr);
					int maxNameW = pw - tw - 18;
					while (name.length() > 3 && client.textRenderer.getWidth(name) > maxNameW) {
						name = name.substring(0, name.length() - 1);
					}

					int timeColor = (!eff.isInfinite() && totalSec <= 10) ? 0xFFFF4D6D : 0xFF9A99A8;
					context.drawText(client.textRenderer, name, px + 11, rowY + 1, 0xFFEAEAF2, false);
					context.drawText(client.textRenderer, timeStr, px + pw - 6 - tw, rowY + 1, timeColor, false);
					rowY += 13;
				}
			}
		}

		if (topHpEnabled) {
			float myHp = Math.max(0.0f, client.player.getHealth());
			float myAbs = Math.max(0.0f, client.player.getAbsorptionAmount());
			String hpStr = myAbs > 0.0f
					? String.format("❤ %.1f HP (+%.1f)", myHp, myAbs)
					: String.format("❤ %.1f HP", myHp);

			int bw = client.textRenderer.getWidth(hpStr) + 18;
			int bx = sw / 2 - bw / 2;
			int by = 48;

			drawRoundedRect(context, bx, by, bw, 16, 8, bgAlpha);
			int textColor = myHp <= 6.0f ? 0xFFFF4D6D : getSecondaryTextColor();
			context.drawCenteredTextWithShadow(client.textRenderer, hpStr, sw / 2, by + 4, textColor);
		}

		if (keystrokesEnabled) {
			int kx = 12;
			int ky = sh / 2 - 20;
			drawKeyBox(context, client, "W", kx + 22, ky, client.options.forwardKey.isPressed(), accent);
			drawKeyBox(context, client, "A", kx, ky + 22, client.options.leftKey.isPressed(), accent);
			drawKeyBox(context, client, "S", kx + 22, ky + 22, client.options.backKey.isPressed(), accent);
			drawKeyBox(context, client, "D", kx + 44, ky + 22, client.options.rightKey.isPressed(), accent);
		}

		if (!targetHudEnabled || currentTarget == null) return;
		LivingEntity target = currentTarget;

		int width = 136;
		int height = 42;
		int x = thudX;
		int y = (thudY >= 0) ? thudY : (sh - height - 38);

		drawRoundedRect(context, x - 1, y - 1, width + 2, height + 2, 11, (accent & 0x00FFFFFF) | 0x66000000);
		drawRoundedRect(context, x, y, width, height, 10, bgAlpha);

		int headSize = 20;
		int hx = x + 6;
		int hy = y + 5;
		if (target instanceof AbstractClientPlayerEntity playerTarget) {
			PlayerSkinDrawer.draw(context, playerTarget.getSkin(), hx, hy, headSize);
		} else {
			drawRoundedRect(context, hx, hy, headSize, headSize, 6, getAccentSoftColor());
			String letter = target.getName().getString().isEmpty() ? "?" : target.getName().getString().substring(0, 1).toUpperCase(Locale.ROOT);
			context.drawCenteredTextWithShadow(client.textRenderer, letter, hx + headSize / 2, hy + 6, 0xFFFFFFFF);
		}

		String name = target.getName().getString();
		if (name.length() > 11) name = name.substring(0, 11);
		context.drawText(client.textRenderer, name, hx + headSize + 6, y + 6, 0xFFFFFFFF, false);

		float hp = Math.max(0.0f, target.getHealth());
		float maxHp = Math.max(1.0f, target.getMaxHealth());
		animatedHealth = MathHelper.lerp(0.15f, animatedHealth, Math.min(hp, maxHp));

		String hpText = String.format("%.0fhp", hp);
		int hpw = client.textRenderer.getWidth(hpText);
		context.drawText(client.textRenderer, hpText, x + width - 7 - hpw, y + 6, getSecondaryTextColor(), false);

		int barX = hx + headSize + 6;
		int barY = y + 18;
		int barW = width - headSize - 19;
		int filledW = (int) (barW * MathHelper.clamp(animatedHealth / maxHp, 0.0f, 1.0f));

		drawRoundedRect(context, barX, barY, barW, 4, 2, 0xFF221F30);
		int barColor = (hp / maxHp) > 0.30f ? accent : 0xFFFF4D6D;
		drawRoundedRect(context, barX, barY, filledW, 4, 2, barColor);

		List<EquipmentSlot> slots = List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.OFFHAND);
		int ix = barX;
		for (EquipmentSlot slot : slots) {
			ItemStack stack = target.getEquippedStack(slot);
			if (!stack.isEmpty()) {
				context.drawItem(stack, ix, y + 24);
				ix += 16;
			}
		}
	}

	private void drawKeyBox(DrawContext context, MinecraftClient client, String label, int x, int y, boolean pressed, int accent) {
		drawRoundedRect(context, x, y, 20, 20, 6, pressed ? accent : 0xB8121117);
		int tw = client.textRenderer.getWidth(label);
		context.drawText(client.textRenderer, label, x + (20 - tw) / 2, y + 6, pressed ? 0xFFFFFFFF : 0xFFB0AFBE, false);
	}

	public static void saveConfig() {
		saveConfigToPath(FabricLoader.getInstance().getConfigDir().resolve("rostvisuals.properties"));
	}

	public static void loadConfig() {
		Path p = FabricLoader.getInstance().getConfigDir().resolve("rostvisuals.properties");
		if (Files.exists(p)) loadConfigFromPath(p);
	}

	public static void saveConfigProfile(String profileName) {
		String clean = profileName.replaceAll("[^a-zA-Z0-9_-]", "").toLowerCase(Locale.ROOT);
		if (clean.isEmpty()) clean = "default";
		saveConfigToPath(FabricLoader.getInstance().getConfigDir().resolve("rostvisuals_" + clean + ".properties"));
	}

	public static boolean loadConfigProfile(String profileName) {
		String clean = profileName.replaceAll("[^a-zA-Z0-9_-]", "").toLowerCase(Locale.ROOT);
		Path p = FabricLoader.getInstance().getConfigDir().resolve("rostvisuals_" + clean + ".properties");
		if (Files.exists(p)) {
			loadConfigFromPath(p);
			saveConfig();
			return true;
		}
		return false;
	}

	public static void deleteConfigProfile(String profileName) {
		try {
			String clean = profileName.replaceAll("[^a-zA-Z0-9_-]", "").toLowerCase(Locale.ROOT);
			Files.deleteIfExists(FabricLoader.getInstance().getConfigDir().resolve("rostvisuals_" + clean + ".properties"));
		} catch (Exception ignored) {
		}
	}

	public static List<String> listConfigProfiles() {
		List<String> profiles = new ArrayList<>();
		try {
			Path dir = FabricLoader.getInstance().getConfigDir();
			try (var stream = Files.list(dir)) {
				stream.forEach(p -> {
					String fn = p.getFileName().toString();
					if (fn.startsWith("rostvisuals_") && fn.endsWith(".properties")) {
						profiles.add(fn.substring("rostvisuals_".length(), fn.length() - ".properties".length()));
					}
				});
			}
		} catch (Exception ignored) {
		}
		return profiles;
	}

	private static void saveConfigToPath(Path path) {
		try {
			Properties props = new Properties();
			props.setProperty("handsEnabled", String.valueOf(handsEnabled));
			props.setProperty("handsMode", String.valueOf(handsMode));
			props.setProperty("chinaHatEnabled", String.valueOf(chinaHatEnabled));
			props.setProperty("chinaHatMode", String.valueOf(chinaHatMode));
			props.setProperty("hitAuraEnabled", String.valueOf(hitAuraEnabled));
			props.setProperty("hitAuraMode", String.valueOf(hitAuraMode));
			props.setProperty("killEffectEnabled", String.valueOf(killEffectEnabled));
			props.setProperty("killEffectMode", String.valueOf(killEffectMode));
			props.setProperty("totemEffectEnabled", String.valueOf(totemEffectEnabled));
			props.setProperty("totemEffectMode", String.valueOf(totemEffectMode));
			props.setProperty("fallDamageEnabled", String.valueOf(fallDamageEnabled));
			props.setProperty("hitColorEnabled", String.valueOf(hitColorEnabled));
			props.setProperty("hitParticlesEnabled", String.valueOf(hitParticlesEnabled));
			props.setProperty("particleStyle", String.valueOf(particleStyle));
			props.setProperty("jumpCirclesEnabled", String.valueOf(jumpCirclesEnabled));
			props.setProperty("blockGridEnabled", String.valueOf(blockGridEnabled));
			props.setProperty("chestFxEnabled", String.valueOf(chestFxEnabled));
			props.setProperty("trailsEnabled", String.valueOf(trailsEnabled));
			props.setProperty("customCrosshairEnabled", String.valueOf(customCrosshairEnabled));
			props.setProperty("noHurtCamEnabled", String.valueOf(noHurtCamEnabled));
			props.setProperty("watermarkEnabled", String.valueOf(watermarkEnabled));
			props.setProperty("wmX", String.valueOf(wmX));
			props.setProperty("wmY", String.valueOf(wmY));
			props.setProperty("targetHudEnabled", String.valueOf(targetHudEnabled));
			props.setProperty("thudX", String.valueOf(thudX));
			props.setProperty("thudY", String.valueOf(thudY));
			props.setProperty("potionHudEnabled", String.valueOf(potionHudEnabled));
			props.setProperty("potX", String.valueOf(potX));
			props.setProperty("potY", String.valueOf(potY));
			props.setProperty("keybindsHudEnabled", String.valueOf(keybindsHudEnabled));
			props.setProperty("kbX", String.valueOf(kbX));
			props.setProperty("kbY", String.valueOf(kbY));
			props.setProperty("deathWaypointEnabled", String.valueOf(deathWaypointEnabled));
			props.setProperty("topHpEnabled", String.valueOf(topHpEnabled));
			props.setProperty("keystrokesEnabled", String.valueOf(keystrokesEnabled));
			props.setProperty("critSoundEnabled", String.valueOf(critSoundEnabled));
			props.setProperty("critSoundMode", String.valueOf(critSoundMode));
			props.setProperty("fullBrightEnabled", String.valueOf(fullBrightEnabled));
			props.setProperty("customSkyEnabled", String.valueOf(customSkyEnabled));
			props.setProperty("skyMode", String.valueOf(skyMode));
			props.setProperty("noWeatherEnabled", String.valueOf(noWeatherEnabled));
			props.setProperty("autoSprintEnabled", String.valueOf(autoSprintEnabled));
			props.setProperty("autoFishEnabled", String.valueOf(autoFishEnabled));
			props.setProperty("fpsBoostEnabled", String.valueOf(fpsBoostEnabled));
			props.setProperty("hudTheme", String.valueOf(hudTheme));
			props.setProperty("glassBlur", String.valueOf(glassBlur));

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

	private static void loadConfigFromPath(Path path) {
		try {
			Properties props = new Properties();
			try (InputStream in = Files.newInputStream(path)) {
				props.load(in);
			}
			handsEnabled = Boolean.parseBoolean(props.getProperty("handsEnabled", "false"));
			handsMode = Integer.parseInt(props.getProperty("handsMode", "0"));
			chinaHatEnabled = Boolean.parseBoolean(props.getProperty("chinaHatEnabled", "true"));
			chinaHatMode = Integer.parseInt(props.getProperty("chinaHatMode", "0"));
			hitAuraEnabled = Boolean.parseBoolean(props.getProperty("hitAuraEnabled", "false"));
			hitAuraMode = Integer.parseInt(props.getProperty("hitAuraMode", "0"));
			killEffectEnabled = Boolean.parseBoolean(props.getProperty("killEffectEnabled", "false"));
			killEffectMode = Integer.parseInt(props.getProperty("killEffectMode", "1"));
			totemEffectEnabled = Boolean.parseBoolean(props.getProperty("totemEffectEnabled", "true"));
			totemEffectMode = Integer.parseInt(props.getProperty("totemEffectMode", "0"));
			fallDamageEnabled = Boolean.parseBoolean(props.getProperty("fallDamageEnabled", "true"));
			hitColorEnabled = Boolean.parseBoolean(props.getProperty("hitColorEnabled", "false"));
			hitParticlesEnabled = Boolean.parseBoolean(props.getProperty("hitParticlesEnabled", "false"));
			particleStyle = Integer.parseInt(props.getProperty("particleStyle", "0"));
			jumpCirclesEnabled = Boolean.parseBoolean(props.getProperty("jumpCirclesEnabled", "false"));
			blockGridEnabled = Boolean.parseBoolean(props.getProperty("blockGridEnabled", "false"));
			chestFxEnabled = Boolean.parseBoolean(props.getProperty("chestFxEnabled", "false"));
			trailsEnabled = Boolean.parseBoolean(props.getProperty("trailsEnabled", "false"));
			customCrosshairEnabled = Boolean.parseBoolean(props.getProperty("customCrosshairEnabled", "false"));
			noHurtCamEnabled = Boolean.parseBoolean(props.getProperty("noHurtCamEnabled", "false"));
			watermarkEnabled = Boolean.parseBoolean(props.getProperty("watermarkEnabled", "true"));
			wmX = Integer.parseInt(props.getProperty("wmX", "-1"));
			wmY = Integer.parseInt(props.getProperty("wmY", "26"));
			targetHudEnabled = Boolean.parseBoolean(props.getProperty("targetHudEnabled", "true"));
			thudX = Integer.parseInt(props.getProperty("thudX", "12"));
			thudY = Integer.parseInt(props.getProperty("thudY", "-1"));
			potionHudEnabled = Boolean.parseBoolean(props.getProperty("potionHudEnabled", "true"));
			potX = Integer.parseInt(props.getProperty("potX", "-1"));
			potY = Integer.parseInt(props.getProperty("potY", "-1"));
			keybindsHudEnabled = Boolean.parseBoolean(props.getProperty("keybindsHudEnabled", "true"));
			kbX = Integer.parseInt(props.getProperty("kbX", "10"));
			kbY = Integer.parseInt(props.getProperty("kbY", "28"));
			deathWaypointEnabled = Boolean.parseBoolean(props.getProperty("deathWaypointEnabled", "true"));
			topHpEnabled = Boolean.parseBoolean(props.getProperty("topHpEnabled", "false"));
			keystrokesEnabled = Boolean.parseBoolean(props.getProperty("keystrokesEnabled", "false"));
			critSoundEnabled = Boolean.parseBoolean(props.getProperty("critSoundEnabled", "false"));
			critSoundMode = Integer.parseInt(props.getProperty("critSoundMode", "1"));
			fullBrightEnabled = Boolean.parseBoolean(props.getProperty("fullBrightEnabled", "false"));
			customSkyEnabled = Boolean.parseBoolean(props.getProperty("customSkyEnabled", "false"));
			skyMode = Integer.parseInt(props.getProperty("skyMode", "1"));
			noWeatherEnabled = Boolean.parseBoolean(props.getProperty("noWeatherEnabled", "false"));
			autoSprintEnabled = Boolean.parseBoolean(props.getProperty("autoSprintEnabled", "false"));
			autoFishEnabled = Boolean.parseBoolean(props.getProperty("autoFishEnabled", "false"));
			fpsBoostEnabled = Boolean.parseBoolean(props.getProperty("fpsBoostEnabled", "false"));
			hudTheme = Integer.parseInt(props.getProperty("hudTheme", "5"));
			glassBlur = Boolean.parseBoolean(props.getProperty("glassBlur", "true"));

			keyBindingsMap.clear();
			String mapStr = props.getProperty("keyBindingsMap", "");
			if (!mapStr.isEmpty()) {				for (String item : mapStr.split(";;")) {
					String[] kv = item.split("=>", 2);
					if (kv.length == 2) {
						keyBindingsMap.put(Integer.parseInt(kv[0]), kv[1]);
					}
				}
			}
		} catch (Exception ignored) {
		}
	}

	public static class PulseStyleScreen extends Screen {
		private record ModuleCard(String name, String desc, Supplier<String> mode, Supplier<Boolean> enabled, Runnable toggle, Runnable cycle) {}
		private int topTab = 0; // 0 = Visuals, 1 = HUD, 2 = Utilities, 3 = Themes 3x3, 4 = Binds, 5 = Configs
		private int page = 0;
		private boolean searching = false;
		private String searchQuery = "";
		private ModuleCard sideSettingsCard = null;

		private int selectedKeyCode = GLFW.GLFW_KEY_V;
		private int actionType = 0;
		private String cmdInput = "/home";
		private int moduleIndex = 0;
		private int swapIndex = 0;
		private boolean typingCommand = false;
		private int draggingHud = 0;

		private String configNameInput = "pvp";
		private boolean typingConfigName = false;

		private static final List<String> ALL_MODULES = List.of(
				"China Hat", "Custom Hand", "Hit Aura", "Kill Effect", "Totem Effect",
				"Fall Damage", "Hit Color", "Particles", "Jump Circles", "Player Trails",
				"Block Grid", "Chest Aura", "Crosshair", "Render Tweaks",
				"Watermark", "Target HUD", "Potions", "Keybinds List", "Death Waypoint",
				"Top HP", "Keystrokes", "Crit Sound", "Full Bright", "Custom Sky",
				"No Weather", "Auto Sprint", "Auto Fish", "FPS Boost"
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

		public PulseStyleScreen() {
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
				case 0 -> {
					list.add(new ModuleCard("China Hat", "3D конус над головой", () -> chinaHatMode == 1 ? "Радуга" : "Тема GUI",
							() -> chinaHatEnabled, () -> chinaHatEnabled = !chinaHatEnabled, () -> chinaHatMode = (chinaHatMode + 1) % 2));

					list.add(new ModuleCard("Custom Hand", "Вид и размер рук", () -> switch (handsMode) {
						case 1 -> "Маленькие";
						case 2 -> "Стиль 1.8";
						default -> "Компакт PvP";
					}, () -> handsEnabled, () -> handsEnabled = !handsEnabled, () -> handsMode = (handsMode + 1) % 3));

					list.add(new ModuleCard("Hit Aura", "Вихрь при атаке", () -> switch (hitAuraMode) {
						case 1 -> "Жёлтый";
						case 2 -> "Радуга";
						case 3 -> "Чёрный";
						default -> "Тема GUI";
					}, () -> hitAuraEnabled, () -> hitAuraEnabled = !hitAuraEnabled, () -> hitAuraMode = (hitAuraMode + 1) % 4));

					list.add(new ModuleCard("Kill Effect", "6 эффектов убийства", () -> switch (killEffectMode) {
						case 2 -> "Копьё";
						case 3 -> "Салют";
						case 4 -> "Сгорание";
						case 5 -> "Заморозка";
						case 6 -> "Сингулярность";
						default -> "Молот Тора";
					}, () -> killEffectEnabled, () -> killEffectEnabled = !killEffectEnabled, () -> killEffectMode = (killEffectMode % 6) + 1));

					list.add(new ModuleCard("Totem Effect", "5 стилей тотема", () -> switch (totemEffectMode) {
						case 1 -> "Душа";
						case 2 -> "Оковы";
						case 3 -> "Джокер";
						case 4 -> "Сбой";
						default -> "Феникс";
					}, () -> totemEffectEnabled, () -> totemEffectEnabled = !totemEffectEnabled, () -> totemEffectMode = (totemEffectMode + 1) % 5));

					list.add(new ModuleCard("Fall Damage", "Урон и круг падения", () -> "Индикатор",
							() -> fallDamageEnabled, () -> fallDamageEnabled = !fallDamageEnabled, null));

					list.add(new ModuleCard("Hit Color", "Вспышка при ударе", () -> "Неон",
							() -> hitColorEnabled, () -> hitColorEnabled = !hitColorEnabled, null));

					list.add(new ModuleCard("Particles", "Искры при атаке", () -> switch (particleStyle) {
						case 1 -> "Магия";
						case 2 -> "Сердца";
						default -> "Звёзды";
					}, () -> hitParticlesEnabled, () -> hitParticlesEnabled = !hitParticlesEnabled, () -> particleStyle = (particleStyle + 1) % 3));

					list.add(new ModuleCard("Jump Circles", "Круги при прыжке", () -> "Неон",
							() -> jumpCirclesEnabled, () -> jumpCirclesEnabled = !jumpCirclesEnabled, null));

					list.add(new ModuleCard("Player Trails", "Светящийся след", () -> "Линия",
							() -> trailsEnabled, () -> trailsEnabled = !trailsEnabled, null));

					list.add(new ModuleCard("Block Grid", "Сетка блоков", () -> "Сетка",
							() -> blockGridEnabled, () -> blockGridEnabled = !blockGridEnabled, null));

					list.add(new ModuleCard("Chest Aura", "Кольца сундуков", () -> "Изумруд",
							() -> chestFxEnabled, () -> chestFxEnabled = !chestFxEnabled, null));

					list.add(new ModuleCard("Crosshair", "Неоновый прицел", () -> "Прицел",
							() -> customCrosshairEnabled, () -> customCrosshairEnabled = !customCrosshairEnabled, null));

					list.add(new ModuleCard("Render Tweaks", "Без тряски экрана", () -> "NoHurt",
							() -> noHurtCamEnabled, () -> noHurtCamEnabled = !noHurtCamEnabled, null));
				}
				case 1 -> {
					list.add(new ModuleCard("Watermark", "Капсула Ник/Пинг/FPS", () -> "Капсула",
							() -> watermarkEnabled, () -> watermarkEnabled = !watermarkEnabled, null));

					list.add(new ModuleCard("Target HUD", "Скин, HP и броня", () -> "Target",
							() -> targetHudEnabled, () -> targetHudEnabled = !targetHudEnabled, null));

					list.add(new ModuleCard("Potions", "Таймер зелий", () -> "Зелья",
							() -> potionHudEnabled, () -> potionHudEnabled = !potionHudEnabled, null));

					list.add(new ModuleCard("Keybinds List", "Список активных биндов", () -> "Слева",
							() -> keybindsHudEnabled, () -> keybindsHudEnabled = !keybindsHudEnabled, null));

					list.add(new ModuleCard("Death Waypoint", "Метка смерти 13м", () -> "Центр",
							() -> deathWaypointEnabled, () -> deathWaypointEnabled = !deathWaypointEnabled, null));

					list.add(new ModuleCard("Top HP", "Здоровье сверху", () -> "HP",
							() -> topHpEnabled, () -> topHpEnabled = !topHpEnabled, null));

					list.add(new ModuleCard("Keystrokes", "Клавиши WASD", () -> "WASD",
							() -> keystrokesEnabled, () -> keystrokesEnabled = !keystrokesEnabled, null));
				}
				default -> {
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

					list.add(new ModuleCard("Auto Fish", "Авто-рыбалка", () -> "Удочка",
							() -> autoFishEnabled, () -> autoFishEnabled = !autoFishEnabled, null));

					list.add(new ModuleCard("FPS Boost", "Отключает облака", () -> "+FPS",
							() -> fpsBoostEnabled, () -> fpsBoostEnabled = !fpsBoostEnabled, null));
				}
			}
			return list;
		}

		private List<ModuleCard> getVisibleCards() {
			if (searchQuery.isEmpty()) return getTabCards(topTab);
			List<ModuleCard> res = new ArrayList<>();
			String q = searchQuery.toLowerCase(Locale.ROOT);
			for (int t : List.of(0, 1, 2)) {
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
			context.fill(0, 0, this.width, this.height, 0x3808080D);
		}

		@Override
		public void render(DrawContext context, int mouseX, int mouseY, float delta) {
			this.renderBackground(context, mouseX, mouseY, delta);

			int winW = Math.min(430, this.width - 20);
			int winH = Math.min(232, this.height - 44);
			int wx = (this.width - winW) / 2 - (sideSettingsCard != null ? 55 : 0);
			if (wx < 8) wx = 8;
			int wy = (this.height - winH) / 2 - 12;
			int accent = getAccentColor();

			if (draggingHud != 0) {
				context.fill(this.width / 2, 0, this.width / 2 + 1, this.height, (accent & 0x00FFFFFF) | 0x88000000);
				context.fill(0, this.height / 2, this.width, this.height / 2 + 1, (accent & 0x00FFFFFF) | 0x55000000);
			}

			if (targetHudEnabled && currentTarget == null) {
				int dx = thudX;
				int dy = (thudY >= 0) ? thudY : (this.height - 80);
				drawRoundedRect(context, dx - 1, dy - 1, 138, 44, 11, (accent & 0x00FFFFFF) | 0x88000000);
				drawRoundedRect(context, dx, dy, 136, 42, 10, 0xE6111116);
				drawRoundedRect(context, dx + 6, dy + 5, 20, 20, 6, getAccentSoftColor());
				context.drawText(this.textRenderer, "Target HUD", dx + 32, dy + 6, 0xFFFFFFFF, false);
				context.drawText(this.textRenderer, "20hp", dx + 104, dy + 6, getSecondaryTextColor(), false);
				drawRoundedRect(context, dx + 32, dy + 18, 95, 4, 2, accent);
			}

			drawRoundedRect(context, wx - 1, wy - 1, winW + 2, winH + 2, 12, (accent & 0x00FFFFFF) | 0x88000000);
			drawRoundedRect(context, wx, wy, winW, winH, 11, glassBlur ? 0xDC111116 : 0xF5111116);

			List<String> tabs = List.of("Visuals", "HUD", "Utilities", "Themes", "Binds", "Configs");
			int tx = wx + 14;
			int ty = wy + 11;
			for (int i = 0; i < tabs.size(); i++) {
				String label = tabs.get(i);
				int tw = this.textRenderer.getWidth(label);
				boolean active = (topTab == i && !searching);
				context.drawText(this.textRenderer, label, tx, ty, active ? 0xFFFFFFFF : 0xFF7E7D8B, false);
				if (active) {
					drawRoundedRect(context, tx, ty + 11, tw, 2, 1, accent);
				}
				tx += tw + 12;
			}

			int searchX = wx + winW - 22;
			context.drawText(this.textRenderer, "⌕", searchX, ty - 1, searching ? accent : 0xFF9B9AA8, false);

			if (searching) {
				drawRoundedRect(context, wx + 12, wy + 27, winW - 24, 18, 5, 0xE61B1A24);
				String sTxt = searchQuery.isEmpty() ? "Поиск модуля..." : searchQuery + "_";
				context.drawText(this.textRenderer, sTxt, wx + 18, wy + 32, searchQuery.isEmpty() ? 0xFF6B6A7B : 0xFFFFFFFF, false);
			}

			if (topTab == 3 && !searching) {
				renderThemesGridTab(context, wx + 12, wy + 30, winW - 24, winH - 38, accent);
			} else if (topTab == 4 && !searching) {
				renderKeyboardBindsTab(context, wx + 12, wy + 30, winW - 24, winH - 38, accent);
			} else if (topTab == 5 && !searching) {
				renderConfigsTab(context, wx + 12, wy + 30, winW - 24, winH - 38, accent);
			} else {
				List<ModuleCard> cards = getVisibleCards();
				int perPage = 10;
				int maxPage = Math.max(0, (cards.size() - 1) / perPage);
				if (page > maxPage) page = maxPage;

				int startIdx = page * perPage;
				int startY = searching ? (wy + 50) : (wy + 32);
				int gapX = 10;
				int gapY = 6;
				int rowW = (winW - 24 - gapX) / 2;
				int rowH = 29;

				for (int i = 0; i < perPage && (startIdx + i) < cards.size(); i++) {
					ModuleCard c = cards.get(startIdx + i);
					int col = i % 2;
					int row = i / 2;
					int cx = wx + 12 + col * (rowW + gapX);
					int cy = startY + row * (rowH + gapY);
					if (cy + rowH > wy + winH - 14) break;

					boolean on = c.enabled().get();
					drawRoundedRect(context, cx, cy, rowW, rowH, 6, on ? 0xE61B1A24 : 0xCC17161F);
					if (on) {
						drawRoundedRect(context, cx + 1, cy + 5, 2, rowH - 10, 1, accent);
					}

					drawRoundedRect(context, cx + 8, cy + 11, 6, 6, 3, on ? accent : 0xFF3A3948);
					context.drawText(this.textRenderer, c.name(), cx + 19, cy + 10, on ? 0xFFFFFFFF : 0xFF9A99A8, false);

					String modeTxt = c.mode().get();
					int rightPad = cx + rowW - 8;
					if (c.cycle() != null) {
						context.drawText(this.textRenderer, "⚙", rightPad - 8, cy + 10, on ? accent : 0xFF7B7A8B, false);
						rightPad -= 14;
					}
					if (!modeTxt.isEmpty()) {
						int mw = this.textRenderer.getWidth(modeTxt);
						context.drawText(this.textRenderer, modeTxt, rightPad - mw, cy + 10, on ? getSecondaryTextColor() : 0xFF5D5C6D, false);
					}
				}

				if (maxPage > 0) {
					int dotsW = (maxPage + 1) * 12;
					int dx = wx + (winW - dotsW) / 2;
					int dy = wy + winH - 10;
					for (int p = 0; p <= maxPage; p++) {
						drawRoundedRect(context, dx + p * 12, dy, p == page ? 8 : 5, 5, 2, p == page ? accent : 0xFF4A4958);
					}
				}
			}

			if (sideSettingsCard != null) {
				int swPanel = 148;
				int sxPanel = wx + winW + 8;
				if (sxPanel + swPanel > this.width - 4) sxPanel = this.width - swPanel - 4;
				int syPanel = wy;

				drawRoundedRect(context, sxPanel - 1, syPanel - 1, swPanel + 2, 118, 11, accent);
				drawRoundedRect(context, sxPanel, syPanel, swPanel, 116, 10, 0xF213121A);

				context.drawText(this.textRenderer, sideSettingsCard.name(), sxPanel + 10, syPanel + 10, 0xFFFFFFFF, false);
				context.drawText(this.textRenderer, "✕", sxPanel + swPanel - 16, syPanel + 10, 0xFF9B9AA8, false);
				context.drawText(this.textRenderer, sideSettingsCard.desc(), sxPanel + 10, syPanel + 24, 0xFF7E7D8B, false);

				boolean isOn = sideSettingsCard.enabled().get();
				drawRoundedRect(context, sxPanel + 10, syPanel + 42, swPanel - 20, 24, 6, isOn ? accent : 0xFF23222F);
				context.drawText(this.textRenderer, isOn ? "Статус: ВКЛЮЧЁН" : "Статус: ВЫКЛЮЧЕН", sxPanel + 16, syPanel + 50, 0xFFFFFFFF, false);

				if (sideSettingsCard.cycle() != null) {
					drawRoundedRect(context, sxPanel + 10, syPanel + 74, swPanel - 20, 26, 6, 0xFF1F1E2A);
					context.drawText(this.textRenderer, "Режим: " + sideSettingsCard.mode().get(), sxPanel + 16, syPanel + 83, getSecondaryTextColor(), false);
				}
			}

			int dockW = 204;
			int dockH = 26;
			int dockX = wx + (winW - dockW) / 2;
			int dockY = wy + winH + 7;
			drawRoundedRect(context, dockX - 1, dockY - 1, dockW + 2, dockH + 2, 9, (accent & 0x00FFFFFF) | 0x66000000);
			drawRoundedRect(context, dockX, dockY, dockW, dockH, 8, 0xE6111116);

			List<String> dockIcons = List.of("✦", "▣", "☀", "◈", "⌨", "💾");
			for (int i = 0; i < dockIcons.size(); i++) {
				int ix = dockX + 8 + i * 32;
				int iy = dockY + 4;
				boolean act = (topTab == i);
				if (act) {
					drawRoundedRect(context, ix, iy, 26, 18, 5, getAccentSoftColor());
				}
				context.drawText(this.textRenderer, dockIcons.get(i), ix + 9, iy + 5, act ? accent : 0xFF8B8A99, false);
			}
		}

		private void renderThemesGridTab(DrawContext ctx, int x, int y, int w, int h, int accent) {
			List<String> names = List.of("Лаванда", "Океан", "Изумруд", "Янтарь", "Неон", "Рубин", "Сакура", "Космос", "Лёд");
			List<Integer> colors = List.of(0xFF8B5CF6, 0xFF00D4FF, 0xFF22C55E, 0xFFFACC15, 0xFF10B981, 0xFFF43F5E, 0xFFEC4899, 0xFF6366F1, 0xFFE2E8F0);

			int gap = 8;
			int cw = (w - gap * 2) / 3;
			int ch = (h - 28 - gap * 2) / 3;

			for (int i = 0; i < 9; i++) {
				int col = i % 3;
				int row = i / 3;
				int cx = x + col * (cw + gap);
				int cy = y + row * (ch + gap);
				int cMain = colors.get(i);
				boolean sel = (hudTheme == i);

				drawRoundedRect(ctx, cx - 1, cy - 1, cw + 2, ch + 2, 7, sel ? cMain : 0x22FFFFFF);
				drawRoundedRect(ctx, cx, cy, cw, ch, 6, 0xE6181721);

				ctx.drawText(this.textRenderer, names.get(i), cx + 8, cy + 6, sel ? 0xFFFFFFFF : 0xFFB0AFBE, false);

				for (int d = 0; d < 4; d++) {
					int dotCol = (d == 0) ? cMain : (d == 1 ? ((cMain & 0x00FFFFFF) | 0xAA000000) : (d == 2 ? 0xFF282736 : 0xFFFFFFFF));
					drawRoundedRect(ctx, cx + 8 + d * 13, cy + ch - 13, 8, 8, 4, dotCol);
				}
			}

			int by = y + h - 22;
			drawRoundedRect(ctx, x, by, w / 2 - 4, 20, 6, glassBlur ? accent : 0xFF22212E);
			ctx.drawText(this.textRenderer, "Прозрачность стекла: " + (glassBlur ? "ВКЛ" : "ВЫКЛ"), x + 8, by + 6, 0xFFFFFFFF, false);

			drawRoundedRect(ctx, x + w / 2 + 4, by, w / 2 - 4, 20, 6, 0xFF22212E);
			ctx.drawText(this.textRenderer, "Сбросить позиции HUD", x + w / 2 + 12, by + 6, getSecondaryTextColor(), false);
		}
		private void renderConfigsTab(DrawContext ctx, int x, int y, int w, int h, int accent) {
			drawRoundedRect(ctx, x, y, w, h, 8, 0xCC181721);
			ctx.drawText(this.textRenderer, "Профили настроек (Configs)", x + 12, y + 10, 0xFFFFFFFF, false);

			int inputY = y + 26;
			int inputW = w - 92;
			drawRoundedRect(ctx, x + 12, inputY, inputW, 22, 6, 0xFF121117);
			String dispCfg = typingConfigName ? (configNameInput + "_") : configNameInput;
			ctx.drawText(this.textRenderer, "Имя профиля: " + dispCfg, x + 18, inputY + 7, typingConfigName ? 0xFFFFFFFF : getSecondaryTextColor(), false);

			drawRoundedRect(ctx, x + w - 74, inputY, 62, 22, 6, accent);
			ctx.drawText(this.textRenderer, "+ Создать", x + w - 67, inputY + 7, 0xFFFFFFFF, false);

			List<String> profiles = listConfigProfiles();
			int py = y + 58;
			if (profiles.isEmpty()) {
				ctx.drawText(this.textRenderer, "Пока нет сохранённых конфигов. Нажми на поле выше и создай!", x + 12, py + 6, 0xFF7E7D8B, false);
			} else {
				for (int i = 0; i < Math.min(4, profiles.size()); i++) {
					String prof = profiles.get(i);
					int ry = py + i * 30;
					drawRoundedRect(ctx, x + 12, ry, w - 24, 25, 6, 0xFF201F2B);
					ctx.drawText(this.textRenderer, prof, x + 20, ry + 8, 0xFFFFFFFF, false);

					drawRoundedRect(ctx, x + w - 126, ry + 3, 56, 19, 4, accent);
					ctx.drawText(this.textRenderer, "Загрузить", x + w - 121, ry + 8, 0xFFFFFFFF, false);

					drawRoundedRect(ctx, x + w - 64, ry + 3, 46, 19, 4, 0xFF2E222B);
					ctx.drawText(this.textRenderer, "Удалить", x + w - 60, ry + 8, 0xFFFF6B8B, false);
				}
			}
		}

		private void renderKeyboardBindsTab(DrawContext ctx, int x, int y, int w, int h, int accent) {
			drawRoundedRect(ctx, x, y, w, 108, 7, 0xCC181721);

			int keyGap = 3;
			int keyH = 14;

			for (int r = 0; r < KB_LABELS.size(); r++) {
				int cols = KB_LABELS.get(r).size();
				int ky = y + 6 + r * (keyH + 3);
				int rowInnerW = w - 8;

				if (r == 5) {
					List<Integer> widths = List.of(42, 42, rowInnerW - 90);
					int curX = x + 4;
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

			int py = y + 114;
			int ph = h - 114;
			drawRoundedRect(ctx, x, py, w, ph, 7, 0xCC181721);

			String keyTitle = "Клавиша " + getSelectedKeyLabel() + " -> " + formatActionHuman(keyBindingsMap.get(selectedKeyCode));
			ctx.drawText(this.textRenderer, keyTitle, x + 8, py + 6, 0xFFFFFFFF, false);

			List<String> types = List.of("Команда", "Модуль", "Свап");
			int tx = x + 8;
			int ty = py + 19;
			for (int i = 0; i < types.size(); i++) {
				int tw = this.textRenderer.getWidth(types.get(i)) + 10;
				boolean active = (actionType == i);
				drawRoundedRect(ctx, tx, ty, tw, 15, 4, active ? accent : 0xFF242330);
				ctx.drawText(this.textRenderer, types.get(i), tx + 5, ty + 4, active ? 0xFFFFFFFF : 0xFF9D9CAC, false);
				tx += tw + 5;
			}

			int valY = py + 38;
			int valW = w - 84;
			drawRoundedRect(ctx, x + 8, valY, valW, 18, 4, 0xFF121117);

			if (actionType == 0) {
				String disp = typingCommand ? (cmdInput + "_") : cmdInput;
				ctx.drawText(this.textRenderer, disp, x + 12, valY + 5, typingCommand ? 0xFFFFFFFF : getSecondaryTextColor(), false);
			} else if (actionType == 1) {
				ctx.drawText(this.textRenderer, ALL_MODULES.get(moduleIndex), x + 12, valY + 5, getSecondaryTextColor(), false);
			} else {
				String swapName = (swapIndex == 1) ? "Копьё+Рука" : "Булава+Меч";
				ctx.drawText(this.textRenderer, swapName, x + 12, valY + 5, getSecondaryTextColor(), false);
			}

			int saveX = x + w - 72;
			drawRoundedRect(ctx, saveX, valY, 36, 18, 4, accent);
			ctx.drawText(this.textRenderer, "Ок", saveX + 12, valY + 5, 0xFFFFFFFF, false);

			int delX = x + w - 32;
			drawRoundedRect(ctx, delX, valY, 24, 18, 4, 0xFF2B2A36);
			ctx.drawText(this.textRenderer, "Х", delX + 9, valY + 5, 0xFFFF6B8B, false);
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
			ctx.drawText(this.textRenderer, lbl, kx + (kw - lw) / 2, ky + 3,
					selected ? 0xFFFFFFFF : (hasBind ? getSecondaryTextColor() : 0xFFB0AFBE), false);
		}

		@Override
		public boolean mouseClicked(Click click, boolean doubled) {
			double mouseX = click.x();
			double mouseY = click.y();

			int winW = Math.min(430, this.width - 20);
			int winH = Math.min(232, this.height - 44);
			int wx = (this.width - winW) / 2 - (sideSettingsCard != null ? 55 : 0);
			if (wx < 8) wx = 8;
			int wy = (this.height - winH) / 2 - 12;

			if (sideSettingsCard != null) {
				int swPanel = 148;
				int sxPanel = wx + winW + 8;
				if (sxPanel + swPanel > this.width - 4) sxPanel = this.width - swPanel - 4;
				int syPanel = wy;
				if (mouseX >= sxPanel && mouseX <= sxPanel + swPanel && mouseY >= syPanel && mouseY <= syPanel + 116) {
					if (mouseX >= sxPanel + swPanel - 22 && mouseY <= syPanel + 22) {
						sideSettingsCard = null;
					} else if (mouseY >= syPanel + 42 && mouseY <= syPanel + 66) {
						sideSettingsCard.toggle().run();
						saveConfig();
					} else if (sideSettingsCard.cycle() != null && mouseY >= syPanel + 74 && mouseY <= syPanel + 100) {
						sideSettingsCard.cycle().run();
						saveConfig();
					}
					return true;
				}
			}

			int dockW = 204;
			int dockH = 26;
			int dockX = wx + (winW - dockW) / 2;
			int dockY = wy + winH + 7;
			if (mouseX >= dockX && mouseX <= dockX + dockW && mouseY >= dockY && mouseY <= dockY + dockH) {
				for (int i = 0; i < 6; i++) {
					int ix = dockX + 8 + i * 32;
					if (mouseX >= ix && mouseX <= ix + 26) {
						topTab = i;
						page = 0;
						searching = false;
						typingConfigName = false;
						sideSettingsCard = null;
						searchQuery = "";
						if (topTab == 4) syncEditorFromSelectedKey();
						return true;
					}
				}
				return true;
			}

			if (mouseX < wx || mouseX > wx + winW || mouseY < wy || mouseY > wy + winH) {
				int curWmX = (wmX >= 0) ? wmX : (this.width - 240);
				if (watermarkEnabled && mouseX >= curWmX - 10 && mouseX <= curWmX + 245 && mouseY >= wmY - 6 && mouseY <= wmY + 26) {
					draggingHud = 1;
					return true;
				}
				int curPotX = (potX >= 0) ? potX : (this.width - 135);
				int curPotY = (potY >= 0) ? potY : (this.height - 95);
				if (potionHudEnabled && mouseX >= curPotX - 10 && mouseX <= curPotX + 135 && mouseY >= curPotY - 6 && mouseY <= curPotY + 95) {
					draggingHud = 2;
					return true;
				}
				int curThudY = (thudY >= 0) ? thudY : (this.height - 85);
				if (targetHudEnabled && mouseX >= thudX - 10 && mouseX <= thudX + 145 && mouseY >= curThudY - 6 && mouseY <= curThudY + 50) {
					draggingHud = 3;
					return true;
				}
				if (keybindsHudEnabled && mouseX >= kbX - 10 && mouseX <= kbX + 118 && mouseY >= kbY - 6 && mouseY <= kbY + 85) {
					draggingHud = 4;
					return true;
				}
				this.close();
				return true;
			}

			List<String> tabs = List.of("Visuals", "HUD", "Utilities", "Themes", "Binds", "Configs");
			int tx = wx + 14;
			int ty = wy + 11;
			for (int i = 0; i < tabs.size(); i++) {
				int tw = this.textRenderer.getWidth(tabs.get(i));
				if (mouseX >= tx - 4 && mouseX <= tx + tw + 4 && mouseY >= ty - 4 && mouseY <= ty + 15) {
					topTab = i;
					page = 0;
					searching = false;
					typingConfigName = false;
					sideSettingsCard = null;
					searchQuery = "";
					if (topTab == 4) syncEditorFromSelectedKey();
					return true;
				}
				tx += tw + 12;
			}

			int searchX = wx + winW - 22;
			if (mouseX >= searchX - 5 && mouseX <= searchX + 14 && mouseY >= ty - 5 && mouseY <= ty + 15) {
				searching = !searching;
				if (!searching) searchQuery = "";
				page = 0;
				return true;
			}

			if (topTab == 3 && !searching) {
				int gx = wx + 12;
				int gy = wy + 30;
				int gw = winW - 24;
				int gh = winH - 38;
				int gap = 8;
				int cw = (gw - gap * 2) / 3;
				int ch = (gh - 28 - gap * 2) / 3;
				for (int i = 0; i < 9; i++) {
					int col = i % 3;
					int row = i / 3;
					int cx = gx + col * (cw + gap);
					int cy = gy + row * (ch + gap);
					if (mouseX >= cx && mouseX <= cx + cw && mouseY >= cy && mouseY <= cy + ch) {
						hudTheme = i;
						saveConfig();
						return true;
					}
				}
				int by = gy + gh - 22;
				if (mouseY >= by && mouseY <= by + 20) {
					if (mouseX < gx + gw / 2) {
						glassBlur = !glassBlur;
					} else {
						wmX = -1;
						wmY = 26;
						thudX = 12;
						thudY = -1;
						potX = -1;
						potY = -1;
						kbX = 10;
						kbY = 28;
					}
					saveConfig();
					return true;
				}
				return true;
			}

			if (topTab == 5 && !searching) {
				int gx = wx + 12;
				int gy = wy + 30;
				int gw = winW - 24;
				int inputY = gy + 26;
				int inputW = gw - 92;
				if (mouseX >= gx + 12 && mouseX <= gx + 12 + inputW && mouseY >= inputY && mouseY <= inputY + 22) {
					typingConfigName = true;
					return true;
				}
				if (mouseX >= gx + gw - 74 && mouseX <= gx + gw - 12 && mouseY >= inputY && mouseY <= inputY + 22) {
					typingConfigName = false;
					saveConfigProfile(configNameInput);
					return true;
				}
				List<String> profiles = listConfigProfiles();
				int py = gy + 58;
				for (int i = 0; i < Math.min(4, profiles.size()); i++) {
					int ry = py + i * 30;
					if (mouseY >= ry && mouseY <= ry + 25) {
						String prof = profiles.get(i);
						if (mouseX >= gx + gw - 64) {
							deleteConfigProfile(prof);
						} else if (mouseX >= gx + gw - 126) {
							loadConfigProfile(prof);
						}
						return true;
					}
				}
				return true;
			}

			if (topTab == 4 && !searching) {
				return handleKeyboardTabClick(mouseX, mouseY, wx + 12, wy + 30, winW - 24, winH - 38);
			}

			List<ModuleCard> cards = getVisibleCards();
			int perPage = 10;
			int maxPage = Math.max(0, (cards.size() - 1) / perPage);
			if (maxPage > 0 && mouseY >= wy + winH - 15) {
				page = (page + 1) % (maxPage + 1);
				return true;
			}

			int startIdx = page * perPage;
			int startY = searching ? (wy + 50) : (wy + 32);
			int gapX = 10;
			int gapY = 6;
			int rowW = (winW - 24 - gapX) / 2;
			int rowH = 29;

			for (int i = 0; i < perPage && (startIdx + i) < cards.size(); i++) {
				ModuleCard c = cards.get(startIdx + i);
				int col = i % 2;
				int row = i / 2;
				int cx = wx + 12 + col * (rowW + gapX);
				int cy = startY + row * (rowH + gapY);

				if (mouseX >= cx && mouseX <= cx + rowW && mouseY >= cy && mouseY <= cy + rowH) {
					if (mouseX >= cx + rowW - 26) {
						sideSettingsCard = c;
					} else {
						c.toggle().run();
						saveConfig();
					}
					return true;
				}
			}

			return super.mouseClicked(click, doubled);
		}
		@Override
		public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
			List<ModuleCard> cards = getVisibleCards();
			int maxPage = Math.max(0, (cards.size() - 1) / 10);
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
				int nx = MathHelper.clamp((int) click.x() - 70, 2, this.width - 150);
				if (Math.abs((nx + 75) - this.width / 2) < 8) nx = this.width / 2 - 75;
				wmX = nx;
				wmY = MathHelper.clamp((int) click.y() - 8, 2, this.height - 20);
				return true;
			} else if (draggingHud == 2) {
				potX = MathHelper.clamp((int) click.x() - 50, 2, this.width - 124);
				potY = MathHelper.clamp((int) click.y() - 10, 2, this.height - 40);
				return true;
			} else if (draggingHud == 3) {
				int nx = MathHelper.clamp((int) click.x() - 68, 2, this.width - 138);
				if (Math.abs((nx + 68) - this.width / 2) < 8) nx = this.width / 2 - 68;
				thudX = nx;
				thudY = MathHelper.clamp((int) click.y() - 20, 2, this.height - 44);
				return true;
			} else if (draggingHud == 4) {
				kbX = MathHelper.clamp((int) click.x() - 40, 2, this.width - 110);
				kbY = MathHelper.clamp((int) click.y() - 10, 2, this.height - 40);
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
			int keyGap = 3;
			int keyH = 14;

			for (int r = 0; r < KB_LABELS.size(); r++) {
				int cols = KB_LABELS.get(r).size();
				int ky = y + 6 + r * (keyH + 3);
				int rowInnerW = w - 8;

				if (r == 5) {
					List<Integer> widths = List.of(42, 42, rowInnerW - 90);
					int curX = x + 4;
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

			int py = y + 114;
			List<String> types = List.of("Команда", "Модуль", "Свап");
			int tx = x + 8;
			int ty = py + 19;
			for (int i = 0; i < types.size(); i++) {
				int tw = this.textRenderer.getWidth(types.get(i)) + 10;
				if (mouseX >= tx && mouseX <= tx + tw && mouseY >= ty && mouseY <= ty + 15) {
					actionType = i;
					typingCommand = (i == 0);
					return true;
				}
				tx += tw + 5;
			}

			int valY = py + 38;
			int valW = w - 84;
			if (mouseX >= x + 8 && mouseX <= x + 8 + valW && mouseY >= valY && mouseY <= valY + 18) {
				if (actionType == 0) typingCommand = !typingCommand;
				else if (actionType == 1) moduleIndex = (moduleIndex + 1) % ALL_MODULES.size();
				else swapIndex = (swapIndex + 1) % 2;
				return true;
			}

			int saveX = x + w - 72;
			if (mouseX >= saveX && mouseX <= saveX + 36 && mouseY >= valY && mouseY <= valY + 18) {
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

			int delX = x + w - 32;
			if (mouseX >= delX && mouseX <= delX + 24 && mouseY >= valY && mouseY <= valY + 18) {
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

			if (topTab == 5 && typingConfigName) {
				if (configNameInput.length() < 12) configNameInput += s;
				return true;
			}
			if (topTab == 4 && typingCommand) {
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
			if (topTab == 5 && typingConfigName) {
				if (key == GLFW.GLFW_KEY_BACKSPACE && !configNameInput.isEmpty()) {
					configNameInput = configNameInput.substring(0, configNameInput.length() - 1);
					return true;
				}
				if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_ESCAPE) {
					typingConfigName = false;
					saveConfigProfile(configNameInput);
					return true;
				}
			}
			if (topTab == 4 && typingCommand) {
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
