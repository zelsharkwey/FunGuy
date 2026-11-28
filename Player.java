import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.List;

/**
 * Fun Guy - the player character.
 *
 * Handles physics (movement, gravity, collision), combat animations (RAM Sword,
 * Black Lightning), Duck, Interact, Neo Matrix Mode, and Coding Idle (after 5s inactivity),
 * drawing the character procedurally with Java2D.
 */
public class Player {

    public enum State { IDLE, CODING_IDLE, WALKING, JUMPING, DUCKING, ATTACKING_SWORD, CASTING_LIGHTNING, INTERACTING }

    // ------------------------------------------------------------------
    // Size and physics (pixels and seconds)
    // ------------------------------------------------------------------
    public static final int WIDTH = 40;
    public static final int STAND_HEIGHT = 160;
    public static final int DUCK_HEIGHT = 104;

    private static final double MOVE_SPEED = 240.0;
    private static final double DUCK_MOVE_SPEED = 100.0;
    private static final double GROUND_ACCEL = 2600.0;
    private static final double AIR_ACCEL = 1500.0;
    private static final double GROUND_FRICTION = 3200.0;
    private static final double AIR_FRICTION = 700.0;
    private static final double BASE_GRAVITY = 2300.0;
    private static final double BASE_JUMP_SPEED = 850.0;
    private static final double MAX_FALL_SPEED = 1500.0;
    private static final double LAND_SQUASH_TIME = 0.16;

    private static final double CODING_IDLE_DELAY = 5.0;
    public static final double SWORD_DURATION = 0.28;
    public static final double SWORD_COOLDOWN = 0.40;
    public static final double LIGHTNING_DURATION = 0.26;
    public static final double LIGHTNING_COOLDOWN = 0.80;
    public static final double INTERACT_DURATION = 0.35;

    // ------------------------------------------------------------------
    // Body geometry (drawn in "character units", feet at y = 0, up is negative)
    // ------------------------------------------------------------------
    private static final double DRAW_SCALE = 0.85;
    private static final double THIGH_LEN = 21.5;
    private static final double SHIN_LEN = 21.5;
    private static final double ANKLE_H = 7.0;
    private static final double STAND_HIP = THIGH_LEN + SHIN_LEN + ANKLE_H;   // 50
    private static final double UPPER_ARM_LEN = 20.0;
    private static final double FOREARM_LEN = 19.0;
    private static final double SHOULDER_Y = -95.0;
    private static final double HEAD_CY = -124.0;

    private static final boolean FACIAL_HAIR = true;

    // ------------------------------------------------------------------
    // Palette (Normal)
    // ------------------------------------------------------------------
    private static final Color OUTLINE = new Color(0x3A3F52);
    private static final Color SKIN = new Color(0xF3CBA7);
    private static final Color SKIN_SHADE = new Color(0xE2AE8B);
    private static final Color BLUSH = new Color(240, 150, 140, 80);
    private static final Color HAIR = new Color(0xF5F5FB);
    private static final Color HAIR_SHADE = new Color(0xE9EAF5);
    private static final Color HAIR_LINE = new Color(0xBFC2DB);
    private static final Color HAIR_HILITE = new Color(255, 255, 255, 230);
    private static final Color HOODIE = new Color(0xF7F7FA);
    private static final Color HOODIE_SHADE = new Color(0xD9DBE7);
    private static final Color HOODIE_FAR = new Color(0xE3E4EE);
    private static final Color PANTS = new Color(0x323B54);
    private static final Color PANTS_FAR = new Color(0x262D40);
    private static final Color SHOE = new Color(0x20242F);
    private static final Color SHOE_FAR = new Color(0x161924);
    private static final Color SOLE = new Color(0xEBECF2);
    private static final Color FRAME = new Color(0x2A2220);
    private static final Color LENS = new Color(215, 235, 250, 110);
    private static final Color BROW = new Color(0xB4B6C8);
    private static final Color FACIAL_HAIR_COLOR = new Color(0xD9DAE4);

    // ------------------------------------------------------------------
    // Palette (Matrix Neo Mode)
    // ------------------------------------------------------------------
    private static final Color NEO_OUTLINE = new Color(0x050709);
    private static final Color NEO_COAT = new Color(0x12141A);
    private static final Color NEO_COAT_SHADE = new Color(0x090A0D);
    private static final Color NEO_COAT_FAR = new Color(0x0D0F14);
    private static final Color NEO_PANTS = new Color(0x0C0D12);
    private static final Color NEO_PANTS_FAR = new Color(0x07080B);
    private static final Color NEO_SHOE = new Color(0x08090C);
    private static final Color NEO_SOLE = new Color(0x1E222B);
    private static final Color NEO_LENS = new Color(8, 12, 10, 245);

    // ------------------------------------------------------------------
    // Pose channels
    // ------------------------------------------------------------------
    private static final int THIGH_N = 0, KNEE_N = 1, FOOT_N = 2;
    private static final int THIGH_F = 3, KNEE_F = 4, FOOT_F = 5;
    private static final int ARM_N = 6, ELBOW_N = 7, ARM_F = 8, ELBOW_F = 9;
    private static final int LEAN = 10, TURN = 11, HAIR_X = 12, HAIR_Y = 13, BREATH = 14, CROUCH_DROP = 15;
    private static final int POSE_SIZE = 16;

    // ------------------------------------------------------------------
    // Hair shapes
    // ------------------------------------------------------------------
    private static final double[][] HAIR_FILL;
    private static final double[][] HAIR_RING;
    private static final double[][] HAIR_FRINGE = {
            {-18, -23, 10}, {-8, -27, 11}, {4, -28, 11}, {15, -26, 11},
            {24, -19, 9}, {-26, -16, 9}
    };

    private static final String[] CODE_SNIPPETS = {
            "public class FunGuy {",
            "  while(alive) code();",
            "  RAM.swing(0xFF00);",
            "  bolt.discharge(9.81);",
            "  if(neo) freezeNearby();",
            "  return JOY_BOY;"
    };

    static {
        List<double[]> fill = new ArrayList<>();
        fill.add(new double[]{0, -14, 26});
        for (int i = 0; i < 9; i++) {
            double a = Math.toRadians(i * 40);
            fill.add(new double[]{22 * Math.cos(a), -14 + 20 * Math.sin(a), 15});
        }
        HAIR_FILL = fill.toArray(new double[0][]);

        List<double[]> ring = new ArrayList<>();
        for (int i = 0; i <= 12; i++) {
            double a = Math.toRadians(150 + i * 20);
            double r = 14.5 + 2.2 * Math.sin(i * 2.3 + 1.0);
            ring.add(new double[]{40 * Math.cos(a), -12 + 36 * Math.sin(a), r});
        }
        ring.add(new double[]{-39, 16, 10});
        ring.add(new double[]{39, 16, 10});
        for (int i = 0; i < 8; i++) {
            double a = Math.toRadians(190 + i * 23);
            ring.add(new double[]{30 * Math.cos(a), -16 + 28 * Math.sin(a), 11});
        }
        HAIR_RING = ring.toArray(new double[0][]);
    }

    // ------------------------------------------------------------------
    // Player Gameplay & Animation State
    // ------------------------------------------------------------------
    private double x;
    private double feetY;
    private double vx;
    private double vy;
    private boolean onGround;
    private boolean facingRight = true;
    private boolean ducking;
    private State state = State.IDLE;

    private int maxHealth = 120;
    private int health = 120;
    private double invulnTimer = 0;
    private double knockbackVx = 0;
    private double neoModeTimer = 0;
    private double gravityScale = 1.0;

    private double animTime;
    private double idleTimer;
    private double walkPhase;
    private double landTimer;
    private double landStrength;
    private double shadowY = Double.NaN;

    // Action timers & cooldowns
    private double swordTimer = 0;
    private double swordCooldownTimer = 0;
    private boolean swordHitApplied = false;

    private double lightningTimer = 0;
    private double lightningCooldownTimer = 0;

    private double interactTimer = 0;

    private double wIdle = 1.0, wWalk = 0.0, wJump = 0.0, wDuck = 0.0, wAction = 0.0;
    private final double[] pose = new double[POSE_SIZE];
    private final double[] poseIdle = new double[POSE_SIZE];
    private final double[] poseWalk = new double[POSE_SIZE];
    private final double[] poseJump = new double[POSE_SIZE];
    private final double[] poseDuck = new double[POSE_SIZE];
    private final double[] poseAction = new double[POSE_SIZE];

    public Player(double x, double feetY) {
        this.x = x;
        this.feetY = feetY;
        blendPose();
    }

    public void reset(double x, double feetY) {
        this.x = x;
        this.feetY = feetY;
        this.vx = 0;
        this.vy = 0;
        this.knockbackVx = 0;
        this.health = maxHealth;
        this.invulnTimer = 0;
        this.neoModeTimer = 0;
        this.idleTimer = 0;
        this.swordTimer = 0;
        this.swordCooldownTimer = 0;
        this.lightningTimer = 0;
        this.lightningCooldownTimer = 0;
        this.interactTimer = 0;
        this.ducking = false;
        this.facingRight = true;
        this.state = State.IDLE;
        blendPose();
    }

    public void setGravityScale(double scale) {
        this.gravityScale = scale;
    }

    public State getState() { return state; }
    public double getX() { return x; }
    public double getFeetY() { return feetY; }
    public double getCenterY() { return feetY - getCurrentHeight() * 0.5; }
    public boolean isFacingRight() { return facingRight; }
    public int getHealth() { return health; }
    public int getMaxHealth() { return maxHealth; }
    public boolean isDead() { return health <= 0; }
    public boolean isInvulnerable() { return invulnTimer > 0 || neoModeTimer > 0; }
    public boolean isNeoMode() { return neoModeTimer > 0; }
    public double getNeoTimer() { return neoModeTimer; }
    public double getSwordCooldownRatio() { return Math.max(0, Math.min(1, swordCooldownTimer / SWORD_COOLDOWN)); }
    public double getLightningCooldownRatio() { return Math.max(0, Math.min(1, lightningCooldownTimer / LIGHTNING_COOLDOWN)); }
    public boolean isSwingingSword() { return swordTimer > 0; }
    public double getSwordProgress() { return 1.0 - (swordTimer / SWORD_DURATION); }
    public boolean isInteracting() { return interactTimer > 0; }

    public void activateNeoMode(double duration) {
        this.neoModeTimer = duration;
        this.invulnTimer = Math.max(this.invulnTimer, duration);
    }

    public int getCurrentHeight() {
        return ducking ? DUCK_HEIGHT : STAND_HEIGHT;
    }

    public Rectangle2D.Double getHitbox() {
        int h = getCurrentHeight();
        return new Rectangle2D.Double(x - WIDTH / 2.0, feetY - h, WIDTH, h);
    }

    /** Returns the active melee hitbox during the middle of the RAM Sword swing. */
    public Rectangle2D.Double getSwordHitbox() {
        if (swordTimer <= 0 || swordHitApplied) return null;
        double progress = getSwordProgress();
        if (progress < 0.2 || progress > 0.85) return null;
        double reach = 112.0;
        double sx = facingRight ? (x + 10) : (x - 10 - reach);
        double sy = feetY - getCurrentHeight() * 0.88;
        return new Rectangle2D.Double(sx, sy, reach, 95.0);
    }

    public void markSwordHitApplied() {
        swordHitApplied = true;
    }

    public boolean tryStartSwordAttack() {
        if (swordCooldownTimer <= 0 && swordTimer <= 0 && !isDead()) {
            swordTimer = SWORD_DURATION;
            swordCooldownTimer = SWORD_COOLDOWN;
            swordHitApplied = false;
            idleTimer = 0;
            return true;
        }
        return false;
    }

    public boolean tryCastLightning() {
        if (lightningCooldownTimer <= 0 && lightningTimer <= 0 && !isDead()) {
            lightningTimer = LIGHTNING_DURATION;
            lightningCooldownTimer = LIGHTNING_COOLDOWN;
            idleTimer = 0;
            return true;
        }
        return false;
    }

    public void triggerInteract() {
        if (!isDead()) {
            interactTimer = INTERACT_DURATION;
            idleTimer = 0;
        }
    }

    public void takeDamage(int amount, double sourceX) {
        if (invulnTimer > 0 || neoModeTimer > 0 || isDead()) return;
        health = Math.max(0, health - amount);
        invulnTimer = 0.85;
        idleTimer = 0;
        double pushDir = (x >= sourceX) ? 1.0 : -1.0;
        knockbackVx = pushDir * 270.0;
        vy = -240.0;
        onGround = false;
    }

    public void heal(int amount) {
        health = Math.min(maxHealth, health + amount);
    }

    // ==================================================================
    // Update
    // ==================================================================
    public void update(double dt, boolean left, boolean right, boolean jump, boolean down,
                       List<Rectangle> solids, int worldWidth) {
        animTime += dt;
        if (invulnTimer > 0) invulnTimer = Math.max(0, invulnTimer - dt);
        if (neoModeTimer > 0) neoModeTimer = Math.max(0, neoModeTimer - dt);
        if (swordTimer > 0) swordTimer = Math.max(0, swordTimer - dt);
        if (swordCooldownTimer > 0) swordCooldownTimer = Math.max(0, swordCooldownTimer - dt);
        if (lightningTimer > 0) lightningTimer = Math.max(0, lightningTimer - dt);
        if (lightningCooldownTimer > 0) lightningCooldownTimer = Math.max(0, lightningCooldownTimer - dt);
        if (interactTimer > 0) interactTimer = Math.max(0, interactTimer - dt);

        boolean anyInput = left || right || jump || down || swordTimer > 0 || lightningTimer > 0 || interactTimer > 0;
        if (anyInput || !onGround || isDead()) {
            idleTimer = 0;
        } else {
            idleTimer += dt;
        }

        if (down && onGround && !isDead()) {
            ducking = true;
        } else if (ducking) {
            if (canStandUp(solids)) {
                ducking = false;
            }
        }

        int dir = isDead() ? 0 : ((right ? 1 : 0) - (left ? 1 : 0));
        double targetSpeed = ducking ? DUCK_MOVE_SPEED : MOVE_SPEED;
        if (dir != 0) {
            if (swordTimer <= 0) {
                facingRight = dir > 0;
            }
            double accel = onGround ? GROUND_ACCEL : AIR_ACCEL;
            vx = approach(vx, dir * targetSpeed, accel * dt);
        } else {
            vx = approach(vx, 0, (onGround ? GROUND_FRICTION : AIR_FRICTION) * dt);
        }

        knockbackVx = approach(knockbackVx, 0, 1400.0 * dt);

        double effGravity = BASE_GRAVITY * gravityScale;
        double effJumpSpeed = BASE_JUMP_SPEED * (gravityScale < 1.0 ? 0.88 : 1.0);

        if (jump && onGround && !ducking && !isDead()) {
            vy = -effJumpSpeed;
            onGround = false;
        }
        vy = Math.min(vy + effGravity * dt, MAX_FALL_SPEED);

        double half = WIDTH / 2.0;
        x += (vx + knockbackVx) * dt;
        if (x < half) {
            x = half;
            vx = 0;
            knockbackVx = 0;
        } else if (x > worldWidth - half) {
            x = worldWidth - half;
            vx = 0;
            knockbackVx = 0;
        }
        for (Rectangle s : solids) {
            if (getHitbox().intersects(s.x, s.y, s.width, s.height)) {
                if (vx + knockbackVx > 0) {
                    x = s.x - half;
                } else if (vx + knockbackVx < 0) {
                    x = s.x + s.width + half;
                }
                vx = 0;
                knockbackVx = 0;
            }
        }

        int curH = getCurrentHeight();
        double prevFeet = feetY;
        double prevTop = feetY - curH;
        boolean wasOnGround = onGround;
        feetY += vy * dt;
        onGround = false;
        for (Rectangle s : solids) {
            if (!getHitbox().intersects(s.x, s.y, s.width, s.height)) {
                continue;
            }
            if (vy >= 0 && prevFeet <= s.y + 2.0) {
                feetY = s.y;
                onGround = true;
                if (!wasOnGround && vy > 300) {
                    landTimer = LAND_SQUASH_TIME;
                    landStrength = Math.min(1.0, vy / 1400.0);
                }
                vy = 0;
            } else if (vy < 0 && prevTop >= s.y + s.height - 2.0) {
                feetY = s.y + s.height + curH;
                vy = 0;
            }
        }
        if (feetY - curH < 0) {
            feetY = curH;
            vy = Math.max(vy, 0);
        }
        if (landTimer > 0) {
            landTimer = Math.max(0, landTimer - dt);
        }

        shadowY = Double.NaN;
        for (Rectangle s : solids) {
            boolean overlapsX = x + half > s.x && x - half < s.x + s.width;
            if (overlapsX && s.y >= feetY - 1.0 && (Double.isNaN(shadowY) || s.y < shadowY)) {
                shadowY = s.y;
            }
        }

        if (swordTimer > 0) {
            state = State.ATTACKING_SWORD;
        } else if (lightningTimer > 0) {
            state = State.CASTING_LIGHTNING;
        } else if (interactTimer > 0) {
            state = State.INTERACTING;
        } else if (!onGround) {
            state = State.JUMPING;
        } else if (ducking) {
            state = State.DUCKING;
        } else if (Math.abs(vx) > 18) {
            state = State.WALKING;
        } else if (idleTimer >= CODING_IDLE_DELAY) {
            state = State.CODING_IDLE;
        } else {
            state = State.IDLE;
        }

        if (state == State.WALKING || (ducking && Math.abs(vx) > 12)) {
            walkPhase += Math.PI * 2 * 2.3 * (Math.abs(vx) / MOVE_SPEED) * dt;
        }

        updateWeights(dt);
        blendPose();
    }

    private boolean canStandUp(List<Rectangle> solids) {
        Rectangle2D.Double standingBox = new Rectangle2D.Double(x - WIDTH / 2.0, feetY - STAND_HEIGHT, WIDTH, STAND_HEIGHT);
        for (Rectangle s : solids) {
            if (standingBox.intersects(s.x, s.y, s.width, s.height)) {
                return false;
            }
        }
        return true;
    }

    private static double approach(double value, double target, double maxDelta) {
        if (value < target) return Math.min(value + maxDelta, target);
        return Math.max(value - maxDelta, target);
    }

    // ==================================================================
    // Animation poses
    // ==================================================================
    private void updateWeights(double dt) {
        double a = 1.0 - Math.exp(-20.0 * dt);
        boolean isAction = (state == State.ATTACKING_SWORD || state == State.CASTING_LIGHTNING || state == State.INTERACTING);
        boolean isIdleLike = (state == State.IDLE || state == State.CODING_IDLE);
        wIdle += ((isIdleLike ? 1 : 0) - wIdle) * a;
        wWalk += ((state == State.WALKING ? 1 : 0) - wWalk) * a;
        wJump += ((state == State.JUMPING ? 1 : 0) - wJump) * a;
        wDuck += ((state == State.DUCKING ? 1 : 0) - wDuck) * a;
        wAction += ((isAction ? 1 : 0) - wAction) * a;

        double sum = wIdle + wWalk + wJump + wDuck + wAction;
        if (sum > 0.0001) {
            wIdle /= sum;
            wWalk /= sum;
            wJump /= sum;
            wDuck /= sum;
            wAction /= sum;
        }
    }

    private void blendPose() {
        fillIdlePose(poseIdle);
        fillWalkPose(poseWalk);
        fillJumpPose(poseJump);
        fillDuckPose(poseDuck);
        fillActionPose(poseAction);
        for (int i = 0; i < POSE_SIZE; i++) {
            pose[i] = wIdle * poseIdle[i]
                    + wWalk * poseWalk[i]
                    + wJump * poseJump[i]
                    + wDuck * poseDuck[i]
                    + wAction * poseAction[i];
        }
    }

    private void fillIdlePose(double[] p) {
        double t = animTime;
        double sway = Math.sin(t * 1.9);
        p[THIGH_N] = 0.03;  p[KNEE_N] = 0.03;  p[FOOT_N] = 0;
        p[THIGH_F] = -0.03; p[KNEE_F] = 0.03;  p[FOOT_F] = 0;

        if (state == State.CODING_IDLE) {
            double typeL = Math.sin(t * 19.0) * 0.14;
            double typeR = Math.cos(t * 21.0) * 0.14;
            p[ARM_N] = 0.72 + typeR;   p[ELBOW_N] = 1.48 - typeR * 0.7;
            p[ARM_F] = 0.65 + typeL;   p[ELBOW_F] = 1.42 - typeL * 0.7;
            p[LEAN] = 0.09;
            p[TURN] = 0.45;
            p[HAIR_X] = Math.sin(t * 2.2) * 1.1;
            p[HAIR_Y] = Math.sin(t * 3.1) * 0.9;
            p[BREATH] = Math.sin(t * 2.6) * 0.015;
            p[CROUCH_DROP] = 2.0;
        } else {
            p[ARM_N] = 0.10 + 0.015 * sway;  p[ELBOW_N] = 0.10;
            p[ARM_F] = -0.10 - 0.015 * sway; p[ELBOW_F] = -0.10;
            p[LEAN] = 0;
            p[TURN] = 0;
            p[HAIR_X] = Math.sin(t * 1.3) * 0.9;
            p[HAIR_Y] = Math.sin(t * 1.9 + 0.8) * 0.7;
            p[BREATH] = Math.sin(t * 2.0) * 0.012;
            p[CROUCH_DROP] = 0;
        }
    }

    private void fillWalkPose(double[] p) {
        double ph = walkPhase;
        double speed = Math.min(1.0, Math.abs(vx) / MOVE_SPEED);
        double amp = 0.55 + 0.45 * speed;
        double s = Math.sin(ph);
        double c = Math.cos(ph);

        p[THIGH_N] = 0.58 * amp * s;
        p[KNEE_N] = 0.08 + 0.95 * amp * Math.max(0, c);
        p[FOOT_N] = 0.40 * Math.max(0, -s) + 0.45 * Math.max(0, c) - 0.12 * Math.pow(Math.max(0, s), 3);

        p[THIGH_F] = -0.58 * amp * s;
        p[KNEE_F] = 0.08 + 0.95 * amp * Math.max(0, -c);
        p[FOOT_F] = 0.40 * Math.max(0, s) + 0.45 * Math.max(0, -c) - 0.12 * Math.pow(Math.max(0, -s), 3);

        p[ARM_N] = -0.55 * amp * s;
        p[ELBOW_N] = 0.25 + 0.55 * amp * Math.max(0, -s);
        p[ARM_F] = 0.55 * amp * s;
        p[ELBOW_F] = 0.25 + 0.55 * amp * Math.max(0, s);

        p[LEAN] = 0.07 * amp;
        p[TURN] = 1;
        p[HAIR_X] = -2.5 * speed;
        p[HAIR_Y] = Math.sin(2 * ph - 1.0) * 1.8 * speed;
        p[BREATH] = Math.sin(animTime * 2.0) * 0.006;
        p[CROUCH_DROP] = 0;
    }

    private void fillJumpPose(double[] p) {
        double f = Math.max(0, Math.min(1, (vy + 350.0) / 700.0));
        f = f * f * (3 - 2 * f);

        p[THIGH_N] = lerp(0.95, 0.45, f);  p[KNEE_N] = lerp(1.35, 0.55, f);  p[FOOT_N] = lerp(0.45, 0.20, f);
        p[THIGH_F] = lerp(-0.50, -0.30, f); p[KNEE_F] = lerp(0.95, 0.35, f); p[FOOT_F] = lerp(0.60, 0.30, f);

        p[ARM_N] = lerp(1.90, 1.60, f);    p[ELBOW_N] = lerp(1.10, 0.30, f);
        p[ARM_F] = lerp(-0.85, -1.00, f);  p[ELBOW_F] = lerp(0.40, 0.20, f);

        p[LEAN] = lerp(0.10, 0.05, f);
        p[TURN] = 1;
        p[HAIR_X] = -2.0;
        p[HAIR_Y] = Math.max(-6, Math.min(6, -vy * 0.007));
        p[BREATH] = 0;
        p[CROUCH_DROP] = 0;
    }

    private void fillDuckPose(double[] p) {
        double waddle = Math.sin(walkPhase) * (Math.abs(vx) > 12 ? 0.18 : 0.0);
        p[THIGH_N] = 1.15 + waddle;   p[KNEE_N] = 1.85;  p[FOOT_N] = 0.65;
        p[THIGH_F] = 0.92 - waddle;   p[KNEE_F] = 1.75;  p[FOOT_F] = 0.65;
        p[ARM_N] = 0.38;              p[ELBOW_N] = 0.85;
        p[ARM_F] = 0.25;              p[ELBOW_F] = 0.75;
        p[LEAN] = 0.24;
        p[TURN] = 0.85;
        p[HAIR_X] = -1.5;
        p[HAIR_Y] = 2.0 + Math.sin(animTime * 3.0) * 0.6;
        p[BREATH] = Math.sin(animTime * 2.5) * 0.015;
        p[CROUCH_DROP] = 24.0;
    }

    private void fillActionPose(double[] p) {
        p[THIGH_N] = 0.28;  p[KNEE_N] = 0.25;  p[FOOT_N] = 0.05;
        p[THIGH_F] = -0.35; p[KNEE_F] = 0.20;  p[FOOT_F] = 0.10;
        p[TURN] = 1.0;
        p[CROUCH_DROP] = ducking ? 22.0 : 2.0;

        if (swordTimer > 0) {
            double prog = getSwordProgress();
            double armAngle = lerp(2.55, 0.55, Math.min(1.0, prog * 1.4));
            p[ARM_N] = armAngle;
            p[ELBOW_N] = lerp(0.55, 0.15, prog);
            p[ARM_F] = -0.65;
            p[ELBOW_F] = 0.50;
            p[LEAN] = lerp(-0.08, 0.22, prog);
            p[HAIR_X] = -4.0;
            p[HAIR_Y] = lerp(-3.0, 3.0, prog);
        } else if (lightningTimer > 0) {
            p[ARM_N] = 1.45;
            p[ELBOW_N] = 0.12;
            p[ARM_F] = -0.55;
            p[ELBOW_F] = 0.85;
            p[LEAN] = 0.16;
            p[HAIR_X] = -5.5 + Math.sin(animTime * 55) * 1.5;
            p[HAIR_Y] = -4.0 + Math.cos(animTime * 55) * 1.5;
        } else {
            p[ARM_N] = 1.15;
            p[ELBOW_N] = 0.45;
            p[ARM_F] = -0.15;
            p[ELBOW_F] = 0.20;
            p[LEAN] = 0.10;
            p[HAIR_X] = -1.0;
            p[HAIR_Y] = 0;
        }
        p[BREATH] = 0;
    }

    private static double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }

    // ==================================================================
    // Drawing
    // ==================================================================
    public void draw(Graphics2D g2) {
        if (neoModeTimer <= 0 && invulnTimer > 0 && ((int) (invulnTimer * 24) % 2 == 0)) {
            return;
        }

        boolean neo = isNeoMode();
        Color outlineCol = neo ? NEO_OUTLINE : OUTLINE;
        Color hoodieCol = neo ? NEO_COAT : HOODIE;
        Color hoodieShadeCol = neo ? NEO_COAT_SHADE : HOODIE_SHADE;
        Color hoodieFarCol = neo ? NEO_COAT_FAR : HOODIE_FAR;
        Color pantsCol = neo ? NEO_PANTS : PANTS;
        Color pantsFarCol = neo ? NEO_PANTS_FAR : PANTS_FAR;
        Color shoeCol = neo ? NEO_SHOE : SHOE;
        Color shoeFarCol = neo ? NEO_SHOE : SHOE_FAR;
        Color soleCol = neo ? NEO_SOLE : SOLE;

        Graphics2D g = (Graphics2D) g2.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);

        drawShadow(g);

        if (neo) {
            double pulse = 0.8 + 0.2 * Math.sin(animTime * 12.0);
            g.setColor(new Color(0, 255, 110, (int) (45 * pulse)));
            g.fill(new Ellipse2D.Double(x - 42, feetY - 155, 84, 160));
            g.setColor(new Color(30, 255, 140, 150));
            g.setStroke(new BasicStroke(1.5f));
            g.draw(new Ellipse2D.Double(x - 36, feetY - 150, 72, 152));
        }

        double sx = 1.0;
        double sy = 1.0;
        if (landTimer > 0) {
            double k = landTimer / LAND_SQUASH_TIME;
            double squash = 0.10 * landStrength * Math.sin(k * Math.PI * 0.5 + 0.2 * (1 - k));
            sy -= squash;
            sx += squash * 0.6;
        } else if (!onGround) {
            double stretch = Math.min(1.0, Math.abs(vy) / 1500.0) * 0.05;
            sy += stretch;
            sx -= stretch * 0.6;
        }

        g.translate(x, feetY);
        g.scale((facingRight ? 1 : -1) * DRAW_SCALE * sx, DRAW_SCALE * sy);
        AffineTransform base = g.getTransform();

        double turn = pose[TURN];

        double dN = THIGH_LEN * Math.cos(pose[THIGH_N]) + SHIN_LEN * Math.cos(pose[THIGH_N] - pose[KNEE_N]);
        double dF = THIGH_LEN * Math.cos(pose[THIGH_F]) + SHIN_LEN * Math.cos(pose[THIGH_F] - pose[KNEE_F]);
        double walkDelta = (1.0 - wJump) * ((STAND_HIP - ANKLE_H) - Math.max(dN, dF));
        double delta = Math.max(walkDelta, pose[CROUCH_DROP]);
        double hipY = -STAND_HIP + delta;

        double shoulderNX = lerp(20, 3, turn);
        double shoulderFX = lerp(-20, -4, turn);
        boolean farArmBehind = turn > 0.5;

        if (farArmBehind) {
            applyUpperBody(g, delta, pose[LEAN], pose[BREATH]);
            drawArm(g, shoulderFX, SHOULDER_Y, pose[ARM_F], pose[ELBOW_F], hoodieFarCol, hoodieShadeCol, outlineCol);
            g.setTransform(base);
        }

        drawLeg(g, lerp(-8, -4, turn), hipY, pose[THIGH_F], pose[KNEE_F], pose[FOOT_F],
                lerp(-0.7, 1.0, turn), pantsFarCol, shoeFarCol, soleCol, outlineCol);
        drawLeg(g, lerp(8, 3, turn), hipY, pose[THIGH_N], pose[KNEE_N], pose[FOOT_N],
                lerp(0.7, 1.0, turn), pantsCol, shoeCol, soleCol, outlineCol);

        applyUpperBody(g, delta, pose[LEAN], pose[BREATH]);
        drawTorso(g, turn, neo, hoodieCol, hoodieShadeCol, outlineCol);
        if (!farArmBehind) {
            drawArm(g, shoulderFX, SHOULDER_Y, pose[ARM_F], pose[ELBOW_F], hoodieCol, hoodieShadeCol, outlineCol);
        }
        drawHead(g, turn, pose[HAIR_X], pose[HAIR_Y], neo, outlineCol);

        double ex = shoulderNX + Math.sin(pose[ARM_N]) * UPPER_ARM_LEN;
        double ey = SHOULDER_Y + Math.cos(pose[ARM_N]) * UPPER_ARM_LEN;
        double fa = pose[ARM_N] + pose[ELBOW_N];
        double wx = ex + Math.sin(fa) * FOREARM_LEN;
        double wy = ey + Math.cos(fa) * FOREARM_LEN;
        double hx = wx + Math.sin(fa) * 3.6;
        double hy = wy + Math.cos(fa) * 3.6;

        if (swordTimer > 0) {
            drawRamSword(g, hx, hy, fa);
        }

        drawArm(g, shoulderNX, SHOULDER_Y, pose[ARM_N], pose[ELBOW_N], hoodieCol, hoodieShadeCol, outlineCol);

        if (lightningTimer > 0) {
            drawHandLightningAura(g, hx, hy);
        }

        g.dispose();

        if (state == State.CODING_IDLE) {
            drawCodingInterface(g2);
        }
    }

    private void drawRamSword(Graphics2D g, double hx, double hy, double armAngle) {
        AffineTransform old = g.getTransform();
        double prog = getSwordProgress();
        double swordAngle = armAngle - Math.PI * 0.42;
        g.translate(hx, hy);
        g.rotate(-swordAngle);

        if (prog > 0.15 && prog < 0.9) {
            g.setColor(new Color(40, 230, 140, (int) (150 * (1.0 - prog))));
            g.fill(new Arc2D.Double(-20, -110, 165, 165, -20, 95, Arc2D.PIE));
            g.setColor(new Color(200, 255, 220, (int) (210 * (1.0 - prog))));
            g.setStroke(new BasicStroke(3.5f));
            g.draw(new Arc2D.Double(-20, -110, 165, 165, -20, 95, Arc2D.OPEN));
        }

        double ramLen = 116.0;
        double ramH = 28.0;

        g.setColor(new Color(0x1E222D));
        g.fill(new RoundRectangle2D.Double(-10, -5, 18, 10, 4, 4));
        g.setColor(OUTLINE);
        g.setStroke(new BasicStroke(1.5f));
        g.draw(new RoundRectangle2D.Double(-10, -5, 18, 10, 4, 4));

        RoundRectangle2D.Double pcb = new RoundRectangle2D.Double(6, -ramH / 2.0, ramLen, ramH, 5, 5);
        g.setPaint(new GradientPaint(6, (float) (-ramH / 2), new Color(0x1E8E5A), 6, (float) (ramH / 2), new Color(0x0E5233)));
        g.fill(pcb);
        g.setColor(new Color(0x0A2E1D));
        g.setStroke(new BasicStroke(2.0f));
        g.draw(pcb);

        g.setColor(new Color(0x0A2E1D));
        g.fill(new Ellipse2D.Double(58, -ramH / 2.0 - 2, 8, 6));

        g.setColor(new Color(0xF6C945));
        for (int px = 12; px < 114; px += 5) {
            if (px >= 56 && px <= 64) continue;
            g.fill(new Rectangle2D.Double(px, ramH / 2.0 - 4.5, 3.2, 4.5));
        }

        g.setColor(new Color(0x1B1F2A));
        for (int i = 0; i < 4; i++) {
            double cx = 14 + i * 25;
            g.fill(new RoundRectangle2D.Double(cx, -9, 18, 14, 2, 2));
            g.setColor(new Color(0x636E88));
            g.setStroke(new BasicStroke(0.9f));
            g.draw(new RoundRectangle2D.Double(cx, -9, 18, 14, 2, 2));
            g.setColor(new Color(0x1B1F2A));
        }

        g.setPaint(new GradientPaint(10, 0, new Color(0x00F5D4), 115, 0, new Color(0x9B5DE5)));
        g.fill(new Rectangle2D.Double(10, -ramH / 2.0 + 1.5, ramLen - 8, 3.0));

        g.setTransform(old);
    }

    private void drawHandLightningAura(Graphics2D g, double hx, double hy) {
        g.setColor(new Color(138, 43, 226, 140));
        g.fill(new Ellipse2D.Double(hx - 14, hy - 14, 28, 28));
        g.setColor(new Color(20, 15, 35, 230));
        g.fill(new Ellipse2D.Double(hx - 7, hy - 7, 14, 14));
        g.setColor(new Color(110, 220, 255));
        g.setStroke(new BasicStroke(1.6f));
        g.draw(new Ellipse2D.Double(hx - 11, hy - 11, 22, 22));
    }

    private void drawCodingInterface(Graphics2D g2) {
        Graphics2D g = (Graphics2D) g2.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        double dir = facingRight ? 1.0 : -1.0;
        double floatY = Math.sin(animTime * 3.0) * 4.0;
        double boxW = 142;
        double boxH = 74;
        double boxX = x + dir * 56 - boxW / 2.0;
        double boxY = feetY - 122 + floatY;

        g.setColor(new Color(70, 210, 255, 45));
        Path2D.Double beam = new Path2D.Double();
        beam.moveTo(x + dir * 14, feetY - 82);
        beam.lineTo(boxX + 8, boxY + boxH);
        beam.lineTo(boxX + boxW - 8, boxY + boxH);
        beam.closePath();
        g.fill(beam);

        RoundRectangle2D.Double win = new RoundRectangle2D.Double(boxX, boxY, boxW, boxH, 10, 10);
        g.setColor(new Color(16, 24, 38, 215));
        g.fill(win);
        g.setColor(new Color(80, 220, 255, 200));
        g.setStroke(new BasicStroke(1.6f));
        g.draw(win);

        g.setColor(new Color(32, 52, 78, 220));
        g.fill(new RoundRectangle2D.Double(boxX + 2, boxY + 2, boxW - 4, 14, 6, 6));
        g.setColor(new Color(255, 95, 86));
        g.fill(new Ellipse2D.Double(boxX + 7, boxY + 6, 5, 5));
        g.setColor(new Color(255, 189, 46));
        g.fill(new Ellipse2D.Double(boxX + 15, boxY + 6, 5, 5));
        g.setColor(new Color(39, 201, 63));
        g.fill(new Ellipse2D.Double(boxX + 23, boxY + 6, 5, 5));

        g.setFont(new Font("Monospaced", Font.BOLD, 9));
        g.setColor(new Color(160, 235, 255));
        g.drawString("FunGuy.java", (int) boxX + 35, (int) boxY + 12);

        int baseLine = (int) (animTime * 2.5);
        for (int row = 0; row < 4; row++) {
            String line = CODE_SNIPPETS[(baseLine + row) % CODE_SNIPPETS.length];
            g.setColor(row % 2 == 0 ? new Color(110, 245, 175) : new Color(165, 215, 255));
            g.drawString(line, (int) boxX + 8, (int) boxY + 27 + row * 12);
        }
        if (((int) (animTime * 4)) % 2 == 0) {
            g.setColor(new Color(110, 245, 175));
            g.fillRect((int) boxX + 126, (int) boxY + 55, 6, 9);
        }

        g.setFont(new Font("Monospaced", Font.BOLD, 11));
        String[] syms = {"{ }", "0x1", "λ", ";"};
        for (int i = 0; i < syms.length; i++) {
            double sy = boxY - 6 - ((animTime * 18 + i * 9) % 22);
            double sx = boxX + 14 + i * 34 + Math.sin(animTime * 3 + i) * 4;
            int alpha = (int) Math.max(0, Math.min(220, 240 - ((animTime * 18 + i * 9) % 22) * 10));
            g.setColor(new Color(120, 245, 255, alpha));
            g.drawString(syms[i], (int) sx, (int) sy);
        }

        g.dispose();
    }

    private void drawShadow(Graphics2D g) {
        if (Double.isNaN(shadowY)) return;
        double height = Math.max(0, shadowY - feetY);
        double k = Math.max(0.35, 1.0 - height / 260.0);
        double w = 54 * k;
        g.setColor(new Color(0, 0, 0, (int) (70 * k)));
        g.fill(new Ellipse2D.Double(x - w / 2, shadowY - 4, w, 8));
    }

    private void applyUpperBody(Graphics2D g, double delta, double lean, double breath) {
        g.translate(0, delta);
        g.rotate(lean, 0, -STAND_HIP);
        g.translate(0, -STAND_HIP);
        g.scale(1.0, 1.0 + breath);
        g.translate(0, STAND_HIP);
    }

    private void strokeLimb(Graphics2D g, Path2D path, float width, Color fill, Color outlineCol) {
        g.setColor(outlineCol);
        g.setStroke(new BasicStroke(width + 3.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(path);
        g.setColor(fill);
        g.setStroke(new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(path);
    }

    private void drawLeg(Graphics2D g, double hipX, double hipY, double thigh, double flex,
                         double footAngle, double shoeScale, Color pants, Color shoe, Color soleCol, Color outlineCol) {
        double kx = hipX + Math.sin(thigh) * THIGH_LEN;
        double ky = hipY + Math.cos(thigh) * THIGH_LEN;
        double shin = thigh - flex;
        double ax = kx + Math.sin(shin) * SHIN_LEN;
        double ay = ky + Math.cos(shin) * SHIN_LEN;

        Path2D.Double path = new Path2D.Double();
        path.moveTo(hipX, hipY);
        path.lineTo(kx, ky);
        path.lineTo(ax, ay);
        strokeLimb(g, path, 11f, pants, outlineCol);

        AffineTransform old = g.getTransform();
        g.translate(ax, ay);
        g.rotate(footAngle * (shoeScale < 0 ? -1 : 1));
        g.scale(shoeScale, 1.0);
        RoundRectangle2D.Double sole = new RoundRectangle2D.Double(-6.5, 2.5, 23, 4.6, 4, 4);
        RoundRectangle2D.Double upper = new RoundRectangle2D.Double(-6, -4.5, 22, 9.5, 9, 9);
        g.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(soleCol);
        g.fill(sole);
        g.setColor(outlineCol);
        g.draw(sole);
        g.setColor(shoe);
        g.fill(upper);
        g.setColor(outlineCol);
        g.draw(upper);
        g.setColor(new Color(255, 255, 255, 60));
        g.fill(new Ellipse2D.Double(1, -3, 9, 2.4));
        g.setTransform(old);
    }

    private void drawArm(Graphics2D g, double shX, double shY, double upper, double flex,
                         Color sleeve, Color cuffShade, Color outlineCol) {
        double ex = shX + Math.sin(upper) * UPPER_ARM_LEN;
        double ey = shY + Math.cos(upper) * UPPER_ARM_LEN;
        double fa = upper + flex;
        double wx = ex + Math.sin(fa) * FOREARM_LEN;
        double wy = ey + Math.cos(fa) * FOREARM_LEN;

        Path2D.Double path = new Path2D.Double();
        path.moveTo(shX, shY);
        path.lineTo(ex, ey);
        path.lineTo(wx, wy);
        strokeLimb(g, path, 10.5f, sleeve, outlineCol);

        Path2D.Double cuff = new Path2D.Double();
        cuff.moveTo(wx - Math.sin(fa) * 4.5, wy - Math.cos(fa) * 4.5);
        cuff.lineTo(wx, wy);
        strokeLimb(g, cuff, 10.5f, cuffShade, outlineCol);

        double hx = wx + Math.sin(fa) * 3.6;
        double hy = wy + Math.cos(fa) * 3.6;
        Ellipse2D.Double hand = new Ellipse2D.Double(hx - 4.8, hy - 4.8, 9.6, 9.6);
        g.setStroke(new BasicStroke(1.6f));
        g.setColor(SKIN);
        g.fill(hand);
        g.setColor(outlineCol);
        g.draw(hand);
    }

    private void drawTorso(Graphics2D g, double turn, boolean neo, Color hoodieCol, Color hoodieShadeCol, Color outlineCol) {
        double hw = 21 - 4 * turn;

        if (neo) {
            Path2D.Double coatTails = new Path2D.Double();
            coatTails.moveTo(-hw - 3, -55);
            coatTails.lineTo(hw + 3, -55);
            coatTails.lineTo(hw + 7, -14);
            coatTails.lineTo(-hw - 7, -14);
            coatTails.closePath();
            g.setColor(NEO_COAT_SHADE);
            g.fill(coatTails);
            g.setColor(outlineCol);
            g.setStroke(new BasicStroke(1.6f));
            g.draw(coatTails);
        }

        RoundRectangle2D.Double body = new RoundRectangle2D.Double(-hw, -101, hw * 2, 55, 20, 20);
        g.setPaint(new GradientPaint((float) -hw, 0, hoodieCol, (float) hw, 0, hoodieShadeCol));
        g.fill(body);
        g.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(outlineCol);
        g.draw(body);

        if (neo) {
            double sh = 3 * turn;
            g.setColor(new Color(0x282C37));
            g.setStroke(new BasicStroke(1.4f));
            g.draw(new Line2D.Double(sh, -98, sh, -46));
            g.setColor(new Color(0x475569));
            g.fill(new Ellipse2D.Double(sh - 1.5, -86, 3, 3));
            g.fill(new Ellipse2D.Double(sh - 1.5, -72, 3, 3));
            g.fill(new Ellipse2D.Double(sh - 1.5, -58, 3, 3));

            RoundRectangle2D.Double highCollar = new RoundRectangle2D.Double(-15 + sh, -107, 30, 14, 6, 6);
            g.setColor(NEO_COAT);
            g.fill(highCollar);
            g.setColor(outlineCol);
            g.draw(highCollar);
            return;
        }

        Path2D.Double pocket = new Path2D.Double();
        pocket.moveTo(-hw + 5, -76);
        pocket.lineTo(hw - 5, -76);
        pocket.lineTo(hw - 3, -58);
        pocket.lineTo(-hw + 3, -58);
        pocket.closePath();
        g.setColor(new Color(0xEDEEF5));
        g.fill(pocket);
        g.setColor(outlineCol);
        g.setStroke(new BasicStroke(1.3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(pocket);

        g.setColor(new Color(0xC9CCDA));
        g.setStroke(new BasicStroke(1.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Arc2D.Double(-hw + 2, -92, 14, 12, 200, 120, Arc2D.OPEN));
        g.draw(new Line2D.Double(hw - 9, -88, hw - 6, -80));

        RoundRectangle2D.Double hem = new RoundRectangle2D.Double(-hw - 0.5, -54, hw * 2 + 1, 8.5, 7, 7);
        g.setColor(new Color(0xE6E7F0));
        g.fill(hem);
        g.setColor(outlineCol);
        g.setStroke(new BasicStroke(1.5f));
        g.draw(hem);

        double sh = 3 * turn;
        Ellipse2D.Double hoodBack = new Ellipse2D.Double(-26, -111, 52, 22);
        g.setColor(new Color(0xF0F0F6));
        g.fill(hoodBack);
        g.setColor(outlineCol);
        g.setStroke(new BasicStroke(1.6f));
        g.draw(hoodBack);
        Ellipse2D.Double collar = new Ellipse2D.Double(-15 + sh, -104, 30, 14);
        g.setColor(new Color(0xE9EAF2));
        g.fill(collar);
        g.setColor(outlineCol);
        g.draw(collar);

        g.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(new Color(0xB4B7CA));
        g.draw(new Line2D.Double(-5 + sh, -92, -6 + sh, -79));
        g.draw(new Line2D.Double(5 + sh, -92, 6 + sh, -79));
        g.setColor(outlineCol);
        g.fill(new Ellipse2D.Double(-7.4 + sh, -80, 2.8, 2.8));
        g.fill(new Ellipse2D.Double(4.6 + sh, -80, 2.8, 2.8));
    }

    private void drawHead(Graphics2D g, double turn, double hairX, double hairY, boolean neo, Color outlineCol) {
        AffineTransform old = g.getTransform();
        g.translate(0, HEAD_CY);

        double hx = hairX + 1.5 * turn;
        double hy = hairY;

        drawCurls(g, HAIR_FILL, hx, hy, false);
        drawCurls(g, HAIR_RING, hx, hy, true);

        double fx = 4.0 * turn;
        Ellipse2D.Double face = new Ellipse2D.Double(-23 + turn, -25, 46 - 2 * turn, 50);
        g.setColor(SKIN);
        g.fill(face);
        g.setColor(SKIN_SHADE);
        g.fill(new Arc2D.Double(-23 + turn, -25, 46 - 2 * turn, 50, 200, 140, Arc2D.CHORD));
        g.setColor(SKIN);
        g.fill(new Ellipse2D.Double(-22 + turn, -25, 44 - 2 * turn, 47));
        g.setStroke(new BasicStroke(1.7f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(outlineCol);
        g.draw(face);

        g.setColor(BLUSH);
        g.fill(new Ellipse2D.Double(fx - 18, 6, 8, 4.5));
        g.fill(new Ellipse2D.Double(fx + 10 - 2 * turn, 6, 8, 4.5));

        g.setStroke(new BasicStroke(1.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(new Color(0xC58E73));
        double nx = fx + 2.2 * turn;
        Path2D.Double nose = new Path2D.Double();
        nose.moveTo(nx - 2.2, 7.2);
        nose.quadTo(nx, 10.4, nx + 2.6, 7.4);
        g.draw(nose);

        if (FACIAL_HAIR) {
            g.setStroke(new BasicStroke(1.2f));
            Ellipse2D.Double stache = new Ellipse2D.Double(fx - 9, 10.3, 18, 5.4);
            g.setColor(FACIAL_HAIR_COLOR);
            g.fill(stache);
            g.setColor(new Color(0x9A9DB5));
            g.draw(stache);
            Ellipse2D.Double goatee = new Ellipse2D.Double(fx - 5, 19.8, 10, 5.6);
            g.setColor(FACIAL_HAIR_COLOR);
            g.fill(goatee);
            g.setColor(new Color(0x9A9DB5));
            g.draw(goatee);
        }
        g.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(new Color(0x8A4B45));
        g.draw(new Arc2D.Double(fx - 4.5, 13.6, 9, 6, 205, 130, Arc2D.OPEN));

        drawCurls(g, HAIR_FRINGE, hx, hy * 0.6, true);

        g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(BROW);
        double lensH = neo ? 10 : 14;
        double nearCx = fx + lerp(10.5, 8.5, turn);
        double farCx = fx - lerp(10.5, 11.5, turn);
        double nearW = lerp(17, 17, turn);
        double farW = lerp(17, 14.5, turn);
        g.draw(new Line2D.Double(nearCx - 5, -11.5, nearCx + 5, -12.2));
        g.draw(new Line2D.Double(farCx - 5, -12.2, farCx + 4, -11.5));

        double lensY = neo ? -6.5 : -8;
        RoundRectangle2D.Double lensN = new RoundRectangle2D.Double(nearCx - nearW / 2, lensY, nearW, lensH, neo ? 5 : 9, neo ? 5 : 9);
        RoundRectangle2D.Double lensF = new RoundRectangle2D.Double(farCx - farW / 2, lensY, farW, lensH, neo ? 5 : 9, neo ? 5 : 9);
        g.setColor(neo ? NEO_LENS : LENS);
        g.fill(lensN);
        g.fill(lensF);

        if (!neo) {
            g.setColor(new Color(0x262633));
            double ex = 1.2 * turn;
            g.fill(new Ellipse2D.Double(nearCx - 1.7 + ex, -3.6, 3.4, 5.2));
            g.fill(new Ellipse2D.Double(farCx - 1.7 + ex, -3.6, 3.4, 5.2));
            g.setColor(Color.WHITE);
            g.fill(new Ellipse2D.Double(nearCx - 0.6 + ex, -3.2, 1.3, 1.3));
            g.fill(new Ellipse2D.Double(farCx - 0.6 + ex, -3.2, 1.3, 1.3));
        }

        g.setStroke(new BasicStroke(2.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(neo ? Color.BLACK : FRAME);
        g.draw(lensN);
        g.draw(lensF);
        g.setStroke(new BasicStroke(2.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Double(farCx + farW / 2, -3, nearCx - nearW / 2, -3));
        g.draw(new Line2D.Double(nearCx + nearW / 2, -3.5, 21.5, -4.5));
        g.setColor(neo ? new Color(0, 255, 120, 170) : new Color(255, 255, 255, 150));
        g.setStroke(new BasicStroke(1.3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Double(nearCx - 5, -4.2, nearCx - 1, -5.2));
        g.draw(new Line2D.Double(farCx - 5, -4.2, farCx - 1, -5.2));

        g.setTransform(old);
    }

    private void drawCurls(Graphics2D g, double[][] blobs, double ox, double oy, boolean details) {
        g.setColor(OUTLINE);
        for (double[] b : blobs) {
            double r = b[2] + 1.7;
            g.fill(new Ellipse2D.Double(b[0] + ox - r, b[1] + oy - r, r * 2, r * 2));
        }
        g.setColor(HAIR);
        for (double[] b : blobs) {
            double r = b[2];
            g.fill(new Ellipse2D.Double(b[0] + ox - r, b[1] + oy - r, r * 2, r * 2));
        }
        if (!details) return;
        int i = 0;
        for (double[] b : blobs) {
            double cx = b[0] + ox;
            double cy = b[1] + oy;
            double r = b[2];

            g.setColor(HAIR_SHADE);
            g.fill(new Arc2D.Double(cx - r + 0.5, cy - r + 0.5, 2 * r - 1, 2 * r - 1, -150, 180, Arc2D.CHORD));

            g.setColor(HAIR_LINE);
            g.setStroke(new BasicStroke(1.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            double start = 200 + 40 * Math.sin(i * 1.7);
            double r1 = r * 0.66;
            g.draw(new Arc2D.Double(cx - r1, cy - r1, 2 * r1, 2 * r1, start, 235, Arc2D.OPEN));
            double r2 = r * 0.34;
            g.draw(new Arc2D.Double(cx - r2 + 0.5, cy - r2, 2 * r2, 2 * r2, start + 120, 220, Arc2D.OPEN));

            g.setColor(HAIR_HILITE);
            g.fill(new Ellipse2D.Double(cx - r * 0.62, cy - r * 0.68, r * 0.5, r * 0.36));
            i++;
        }
    }
}
