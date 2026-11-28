import javax.swing.JPanel;
import javax.swing.Timer;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.event.ActionEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.AffineTransform;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * Fun Guy - Complete 7-Level Edition:
 *   Level 1: Aethelgard University - Faculty of Science Garden (Fungi & Lizards)
 *   Level 2: Mawqef Tanta - Kafr El-Zayat (Mini Microbus Drivers throwing Cigarettes)
 *   Level 3: Al-Qobtan Cafeteria (1-Hit Flying Cockroaches)
 *   Level 4: Underwater Abyss - Davy Jones' Fishmen Crew & Boss Davy Jones
 *   Level 5: Lunar Surface - Strong 6-Armed Moon Aliens (Low Gravity)
 *   Level 6: Riverside City - Tuk-Tuks throwing Cigarettes
 *   Level 7: Underground Sewers - Final Boss Super Dario (Red Shirt & Overalls Plumber)
 *            + Credits Screen: "hope you enjoyed fun guy aka joy boy"
 */
public class GamePanel extends JPanel {

    public static final int WIDTH = 960;
    public static final int HEIGHT = 540;
    private static final int WORLD_WIDTH = 4600; // Expanded larger maps for every level!
    private static final int GROUND_Y = 450;
    private static final int TOTAL_LEVELS = 7;
    private static final double STEP = 1.0 / 120.0;

    private enum ScreenMode { MAIN_MENU, PLAYING, CREDITS }

    private final Timer loopTimer;
    private long lastTime;
    private double accumulator;
    private double worldTime = 0;
    private double creditsTimer = 0;

    private ScreenMode screenMode = ScreenMode.MAIN_MENU;
    private int currentLevel = 1;
    private int menuSelection = 0; // 0..6 for Levels 1..7

    private BufferedImage staticLayer;
    private final List<Rectangle> solids = new ArrayList<>();
    private final List<Rectangle> elevatedPlatforms = new ArrayList<>();
    private final List<Rectangle> stepBlocks = new ArrayList<>();
    private final Rectangle[] menuCards = new Rectangle[TOTAL_LEVELS];
    private final Player player;

    // Entities & Visual Effects
    private final List<Enemy> enemies = new ArrayList<>();
    private final List<EnemyProjectile> enemyProjectiles = new ArrayList<>();
    private final List<NeoPowerUp> neoPowerUps = new ArrayList<>();
    private final List<LightningBolt> bolts = new ArrayList<>();
    private final List<Particle> particles = new ArrayList<>();
    private final List<FloatingText> floatingTexts = new ArrayList<>();
    private final List<LabInteractable> interactables = new ArrayList<>();
    private Rectangle teleporterZone;

    // Matrix freeze global timer (freezes remaining enemies for a substantial duration)
    private double matrixFreezeTimer = 0;

    // Input flags
    private boolean leftDown;
    private boolean rightDown;
    private boolean spaceDown;
    private boolean downDown;
    private boolean jumpRequested;

    // Camera & Progression state
    private double cameraX = 0;
    private double shakeTimer = 0;
    private int score = 0;
    private int notesCollected = 0;
    private boolean gameOver = false;
    private boolean levelComplete = false;
    private String bannerMessage = "";
    private double bannerTimer = 0;

    private final Random rng = new Random(42);

    public GamePanel() {
        setPreferredSize(new Dimension(WIDTH, HEIGHT));
        setFocusable(true);
        setDoubleBuffered(true);

        // 2-row grid layout for all 7 level cards on the Main Menu
        for (int i = 0; i < 4; i++) {
            menuCards[i] = new Rectangle(36 + i * 226, 134, 210, 146);
        }
        for (int i = 4; i < TOTAL_LEVELS; i++) {
            int col = i - 4;
            menuCards[i] = new Rectangle(149 + col * 226, 296, 210, 146);
        }

        player = new Player(160, GROUND_Y);
        loadLevel(1, false);

        addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                if (screenMode == ScreenMode.MAIN_MENU) {
                    for (int i = 0; i < TOTAL_LEVELS; i++) {
                        if (menuCards[i].contains(e.getPoint())) {
                            menuSelection = i;
                            loadLevel(i + 1, true);
                            return;
                        }
                    }
                } else if (screenMode == ScreenMode.CREDITS) {
                    screenMode = ScreenMode.MAIN_MENU;
                }
            }
        });

        addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                int code = e.getKeyCode();

                if (screenMode == ScreenMode.CREDITS) {
                    if (code == KeyEvent.VK_ENTER || code == KeyEvent.VK_SPACE || code == KeyEvent.VK_M || code == KeyEvent.VK_ESCAPE) {
                        screenMode = ScreenMode.MAIN_MENU;
                    }
                    return;
                }

                // Main Menu Navigation (supports all 7 levels!)
                if (screenMode == ScreenMode.MAIN_MENU) {
                    if (code == KeyEvent.VK_LEFT || code == KeyEvent.VK_A) {
                        menuSelection = (menuSelection + TOTAL_LEVELS - 1) % TOTAL_LEVELS;
                    } else if (code == KeyEvent.VK_RIGHT || code == KeyEvent.VK_D) {
                        menuSelection = (menuSelection + 1) % TOTAL_LEVELS;
                    } else if (code == KeyEvent.VK_UP || code == KeyEvent.VK_W) {
                        menuSelection = (menuSelection >= 4) ? (menuSelection - 4) : Math.min(TOTAL_LEVELS - 1, menuSelection + 4);
                    } else if (code == KeyEvent.VK_DOWN || code == KeyEvent.VK_S) {
                        menuSelection = (menuSelection < 4) ? Math.min(TOTAL_LEVELS - 1, menuSelection + 4) : (menuSelection - 4);
                    } else if (code >= KeyEvent.VK_1 && code <= KeyEvent.VK_7) {
                        int chosen = code - KeyEvent.VK_1;
                        menuSelection = chosen;
                        loadLevel(chosen + 1, true);
                    } else if (code == KeyEvent.VK_ENTER || code == KeyEvent.VK_SPACE) {
                        loadLevel(menuSelection + 1, true);
                    }
                    return;
                }

                // Return to Main Window / Level Select anytime with M or ESC
                if (code == KeyEvent.VK_M || code == KeyEvent.VK_ESCAPE) {
                    clearInputs();
                    screenMode = ScreenMode.MAIN_MENU;
                    return;
                }

                // Quick Level Jump with 1..7
                if (code >= KeyEvent.VK_1 && code <= KeyEvent.VK_7) {
                    loadLevel(code - KeyEvent.VK_0, true);
                    return;
                }

                if (gameOver && code == KeyEvent.VK_R) {
                    loadLevel(currentLevel, true);
                    return;
                }
                if (levelComplete) {
                    if (code == KeyEvent.VK_R) {
                        loadLevel(currentLevel, true);
                        return;
                    }
                    if (code == KeyEvent.VK_N || code == KeyEvent.VK_ENTER || code == KeyEvent.VK_SPACE) {
                        if (currentLevel < TOTAL_LEVELS) {
                            loadLevel(currentLevel + 1, true);
                        } else {
                            creditsTimer = 0;
                            screenMode = ScreenMode.CREDITS;
                        }
                        return;
                    }
                }
                if (gameOver || levelComplete) return;

                switch (code) {
                    case KeyEvent.VK_A:
                    case KeyEvent.VK_LEFT:
                        leftDown = true;
                        break;
                    case KeyEvent.VK_D:
                    case KeyEvent.VK_RIGHT:
                        rightDown = true;
                        break;
                    case KeyEvent.VK_S:
                    case KeyEvent.VK_DOWN:
                        downDown = true;
                        break;
                    case KeyEvent.VK_SPACE:
                        if (!spaceDown) {
                            jumpRequested = true;
                        }
                        spaceDown = true;
                        break;
                    case KeyEvent.VK_J:
                        if (player.tryStartSwordAttack()) {
                            spawnSwordWhooshParticles();
                        }
                        break;
                    case KeyEvent.VK_K:
                        if (player.tryCastLightning()) {
                            fireBlackLightning();
                        }
                        break;
                    case KeyEvent.VK_E:
                        handleInteract();
                        break;
                    default:
                        break;
                }
            }

            @Override
            public void keyReleased(KeyEvent e) {
                switch (e.getKeyCode()) {
                    case KeyEvent.VK_A:
                    case KeyEvent.VK_LEFT:
                        leftDown = false;
                        break;
                    case KeyEvent.VK_D:
                    case KeyEvent.VK_RIGHT:
                        rightDown = false;
                        break;
                    case KeyEvent.VK_S:
                    case KeyEvent.VK_DOWN:
                        downDown = false;
                        break;
                    case KeyEvent.VK_SPACE:
                        spaceDown = false;
                        break;
                    default:
                        break;
                }
            }
        });

        loopTimer = new Timer(1000 / 60, (ActionEvent e) -> tick());
        loopTimer.setCoalesce(true);
    }

    private void clearInputs() {
        leftDown = false;
        rightDown = false;
        spaceDown = false;
        downDown = false;
        jumpRequested = false;
    }

    public void start() {
        requestFocusInWindow();
        lastTime = System.nanoTime();
        loopTimer.start();
    }

    public void loadLevel(int levelNum, boolean startPlaying) {
        this.currentLevel = levelNum;
        this.menuSelection = levelNum - 1;
        clearInputs();
        buildLevelGeometry(levelNum);
        staticLayer = createWorldBackground(levelNum);
        resetLevelEntities(levelNum);
        if (startPlaying) {
            screenMode = ScreenMode.PLAYING;
        }
    }

    private void buildLevelGeometry(int level) {
        solids.clear();
        elevatedPlatforms.clear();
        stepBlocks.clear();

        // Main floor across expanded 4600px map
        solids.add(new Rectangle(0, GROUND_Y, WORLD_WIDTH, HEIGHT - GROUND_Y));

        if (level == 1) {
            addStepBlock(720, GROUND_Y - 26, 130, 26);
            addStepBlock(760, GROUND_Y - 52, 90, 26);
            addStepBlock(800, GROUND_Y - 78, 50, 26);
            addElevatedPlatform(850, GROUND_Y - 78, 250, 22);
            addElevatedPlatform(1190, GROUND_Y - 145, 220, 22);
            addElevatedPlatform(1500, GROUND_Y - 95, 230, 22);

            addStepBlock(1960, GROUND_Y - 28, 120, 28);
            addStepBlock(2000, GROUND_Y - 56, 80, 28);
            addElevatedPlatform(2080, GROUND_Y - 56, 260, 22);
            addElevatedPlatform(2430, GROUND_Y - 135, 240, 22);
            addElevatedPlatform(2760, GROUND_Y - 85, 240, 22);

            // Expanded Sector
            addStepBlock(3160, GROUND_Y - 28, 130, 28);
            addElevatedPlatform(3290, GROUND_Y - 70, 260, 22);
            addElevatedPlatform(3640, GROUND_Y - 140, 240, 22);
            addElevatedPlatform(3960, GROUND_Y - 85, 230, 22);
        } else if (level == 2) {
            addStepBlock(640, GROUND_Y - 30, 140, 30);
            addStepBlock(690, GROUND_Y - 60, 90, 30);
            addElevatedPlatform(780, GROUND_Y - 65, 260, 22);
            addElevatedPlatform(1130, GROUND_Y - 130, 240, 22);
            addElevatedPlatform(1460, GROUND_Y - 80, 250, 22);

            addStepBlock(1880, GROUND_Y - 30, 130, 30);
            addElevatedPlatform(2010, GROUND_Y - 65, 270, 22);
            addElevatedPlatform(2380, GROUND_Y - 135, 250, 22);
            addElevatedPlatform(2720, GROUND_Y - 85, 240, 22);

            // Expanded Terminal Sector
            addStepBlock(3120, GROUND_Y - 30, 130, 30);
            addElevatedPlatform(3250, GROUND_Y - 70, 270, 22);
            addElevatedPlatform(3610, GROUND_Y - 135, 240, 22);
            addElevatedPlatform(3930, GROUND_Y - 80, 240, 22);
        } else if (level == 3) {
            addStepBlock(650, GROUND_Y - 28, 120, 28);
            addElevatedPlatform(770, GROUND_Y - 72, 260, 20);
            addElevatedPlatform(1110, GROUND_Y - 140, 250, 20);
            addElevatedPlatform(1450, GROUND_Y - 88, 250, 20);

            addStepBlock(1880, GROUND_Y - 28, 120, 28);
            addElevatedPlatform(2000, GROUND_Y - 75, 270, 20);
            addElevatedPlatform(2360, GROUND_Y - 145, 260, 20);
            addElevatedPlatform(2710, GROUND_Y - 90, 250, 20);

            // Expanded VIP Lounge Sector
            addStepBlock(3120, GROUND_Y - 28, 120, 28);
            addElevatedPlatform(3240, GROUND_Y - 78, 270, 20);
            addElevatedPlatform(3600, GROUND_Y - 142, 250, 20);
            addElevatedPlatform(3930, GROUND_Y - 85, 250, 20);
        } else if (level == 4) {
            // Underwater Sunken Reef & Shipwreck Decks
            addStepBlock(680, GROUND_Y - 28, 130, 28);
            addElevatedPlatform(810, GROUND_Y - 75, 270, 22);
            addElevatedPlatform(1170, GROUND_Y - 145, 250, 22);
            addElevatedPlatform(1510, GROUND_Y - 90, 260, 22);

            addStepBlock(1940, GROUND_Y - 30, 130, 30);
            addElevatedPlatform(2070, GROUND_Y - 78, 280, 22);
            addElevatedPlatform(2440, GROUND_Y - 148, 260, 22);
            addElevatedPlatform(2790, GROUND_Y - 92, 250, 22);

            // Davy Jones' Sunken Galleon Deck Arena
            addElevatedPlatform(3200, GROUND_Y - 82, 270, 22);
            addElevatedPlatform(3560, GROUND_Y - 135, 250, 22);
            addElevatedPlatform(3900, GROUND_Y - 82, 250, 22);
        } else if (level == 5) {
            // Lunar Surface Craters & Moon Base Platforms
            addStepBlock(680, GROUND_Y - 30, 140, 30);
            addElevatedPlatform(830, GROUND_Y - 85, 260, 22);
            addElevatedPlatform(1200, GROUND_Y - 165, 250, 22);
            addElevatedPlatform(1550, GROUND_Y - 105, 260, 22);

            addStepBlock(1980, GROUND_Y - 30, 140, 30);
            addElevatedPlatform(2120, GROUND_Y - 85, 280, 22);
            addElevatedPlatform(2500, GROUND_Y - 165, 260, 22);
            addElevatedPlatform(2860, GROUND_Y - 105, 250, 22);

            addStepBlock(3260, GROUND_Y - 30, 140, 30);
            addElevatedPlatform(3400, GROUND_Y - 90, 280, 22);
            addElevatedPlatform(3780, GROUND_Y - 155, 260, 22);
        } else if (level == 6) {
            // Riverside City Promenade & Bridges
            addStepBlock(660, GROUND_Y - 28, 130, 28);
            addElevatedPlatform(790, GROUND_Y - 68, 270, 22);
            addElevatedPlatform(1150, GROUND_Y - 132, 250, 22);
            addElevatedPlatform(1490, GROUND_Y - 82, 260, 22);

            addStepBlock(1910, GROUND_Y - 28, 130, 28);
            addElevatedPlatform(2040, GROUND_Y - 70, 280, 22);
            addElevatedPlatform(2410, GROUND_Y - 135, 260, 22);
            addElevatedPlatform(2760, GROUND_Y - 84, 250, 22);

            addStepBlock(3180, GROUND_Y - 28, 130, 28);
            addElevatedPlatform(3310, GROUND_Y - 72, 280, 22);
            addElevatedPlatform(3680, GROUND_Y - 135, 250, 22);
            addElevatedPlatform(4000, GROUND_Y - 82, 230, 22);
        } else {
            // Level 7: Underground Sewer Pipes & Super Dario's Boss Chamber
            addStepBlock(660, GROUND_Y - 30, 130, 30);
            addElevatedPlatform(790, GROUND_Y - 74, 260, 22);
            addElevatedPlatform(1140, GROUND_Y - 140, 250, 22);
            addElevatedPlatform(1480, GROUND_Y - 86, 260, 22);

            addStepBlock(1900, GROUND_Y - 30, 130, 30);
            addElevatedPlatform(2030, GROUND_Y - 74, 270, 22);
            addElevatedPlatform(2390, GROUND_Y - 142, 250, 22);
            addElevatedPlatform(2730, GROUND_Y - 86, 250, 22);

            // Super Dario Final Boss Arena Platforms
            addElevatedPlatform(3180, GROUND_Y - 84, 260, 22);
            addElevatedPlatform(3560, GROUND_Y - 142, 260, 22);
            addElevatedPlatform(3930, GROUND_Y - 84, 260, 22);
        }

        // Final steps & Quantum Exit Portal near 4300px
        addStepBlock(4260, GROUND_Y - 26, 260, 26);
        addStepBlock(4300, GROUND_Y - 52, 200, 26);
        teleporterZone = new Rectangle(4345, GROUND_Y - 190, 110, 138);
    }

    private void addElevatedPlatform(int x, int y, int w, int h) {
        Rectangle r = new Rectangle(x, y, w, h);
        solids.add(r);
        elevatedPlatforms.add(r);
    }

    private void addStepBlock(int x, int y, int w, int h) {
        Rectangle r = new Rectangle(x, y, w, h);
        solids.add(r);
        stepBlocks.add(r);
    }

    private void resetLevelEntities(int level) {
        player.reset(160, GROUND_Y);
        player.setGravityScale(level == 5 ? 0.56 : (level == 4 ? 0.72 : 1.0));

        enemies.clear();
        enemyProjectiles.clear();
        neoPowerUps.clear();
        bolts.clear();
        particles.clear();
        floatingTexts.clear();
        interactables.clear();

        cameraX = 0;
        score = 0;
        notesCollected = 0;
        matrixFreezeTimer = 0;
        gameOver = false;
        levelComplete = false;
        bannerTimer = 5.2;

        if (level == 1) {
            bannerMessage = "Level 1: Aethelgard University - Faculty of Science Garden";
            enemies.add(new MutatedFungi(560, GROUND_Y, 440, 700));
            enemies.add(new MutatedLizard(1020, GROUND_Y, 860, 1280));
            enemies.add(new MutatedFungi(1300, GROUND_Y - 145, 1200, 1390));
            enemies.add(new MutatedLizard(1640, GROUND_Y, 1460, 1920));
            enemies.add(new MutatedFungi(1830, GROUND_Y, 1700, 1940));
            enemies.add(new MutatedLizard(2210, GROUND_Y - 56, 2090, 2320));
            enemies.add(new MutatedFungi(2530, GROUND_Y - 135, 2440, 2650));
            enemies.add(new MutatedLizard(2860, GROUND_Y, 2650, 3120));
            enemies.add(new MutatedFungi(3410, GROUND_Y - 70, 3300, 3530));
            enemies.add(new MutatedLizard(3750, GROUND_Y - 140, 3650, 3860));
            enemies.add(new MutatedFungi(4070, GROUND_Y, 3900, 4220));

            interactables.add(new LabInteractable(390, GROUND_Y - 46, LabInteractable.Type.TEXTBOOK,
                    "Physics Note: Black Lightning chains to 2 nearby foes (+150 PTS)", true, false));
            interactables.add(new LabInteractable(960, GROUND_Y - 122, LabInteractable.Type.TEST_TUBES,
                    "Bio-Serum Flasks: Restored +40 HP!", false, true));
            interactables.add(new LabInteractable(1600, GROUND_Y - 142, LabInteractable.Type.LAB_MICROSCOPE,
                    "Lab Terminal: Mutated spores weak to DDR4 RAM slashes (+150 PTS)", true, false));
            interactables.add(new LabInteractable(2540, GROUND_Y - 182, LabInteractable.Type.TEST_TUBES,
                    "Stabilized Reagent: Restored +40 HP!", false, true));
            interactables.add(new LabInteractable(3740, GROUND_Y - 186, LabInteractable.Type.TEXTBOOK,
                    "Quantum Manual: Teleporter online ahead (+150 PTS)", true, false));

            neoPowerUps.add(new NeoPowerUp(1290, GROUND_Y - 185));
            neoPowerUps.add(new NeoPowerUp(3410, GROUND_Y - 115));

        } else if (level == 2) {
            bannerMessage = "Level 2: Mawqef Tanta - Kafr El-Zayat | Dodge the Drivers' Cigarettes!";
            enemies.add(new MiniDriver(560, GROUND_Y, 450, 630));
            enemies.add(new MiniDriver(920, GROUND_Y - 65, 800, 1020));
            enemies.add(new MiniDriver(1250, GROUND_Y - 130, 1150, 1350));
            enemies.add(new MiniDriver(1580, GROUND_Y - 80, 1480, 1690));
            enemies.add(new MiniDriver(1770, GROUND_Y, 1650, 1860));
            enemies.add(new MiniDriver(2140, GROUND_Y - 65, 2020, 2260));
            enemies.add(new MiniDriver(2500, GROUND_Y - 135, 2400, 2610));
            enemies.add(new MiniDriver(2830, GROUND_Y - 85, 2740, 2940));
            enemies.add(new MiniDriver(3380, GROUND_Y - 70, 3270, 3500));
            enemies.add(new MiniDriver(3730, GROUND_Y - 135, 3630, 3830));
            enemies.add(new MiniDriver(4050, GROUND_Y, 3920, 4220));

            interactables.add(new LabInteractable(410, GROUND_Y - 46, LabInteractable.Type.TEXTBOOK,
                    "Tanta - Kafr El-Zayat Route Log: Fare 5 EGP (+150 PTS)", true, false));
            interactables.add(new LabInteractable(880, GROUND_Y - 110, LabInteractable.Type.TEST_TUBES,
                    "Hot Mint Tea from Station Kiosk: Restored +40 HP!", false, true));
            interactables.add(new LabInteractable(1560, GROUND_Y - 125, LabInteractable.Type.LAB_MICROSCOPE,
                    "Station Dispatch Radio: Duck [S] under flying cigarettes! (+150 PTS)", true, false));
            interactables.add(new LabInteractable(2510, GROUND_Y - 180, LabInteractable.Type.TEST_TUBES,
                    "Fresh Sugar Cane Juice: Restored +40 HP!", false, true));
            interactables.add(new LabInteractable(3720, GROUND_Y - 180, LabInteractable.Type.TEXTBOOK,
                    "Kafr El-Zayat Bridge Pass: Next stop Al-Qobtan! (+150 PTS)", true, false));

            neoPowerUps.add(new NeoPowerUp(1245, GROUND_Y - 170));
            neoPowerUps.add(new NeoPowerUp(3380, GROUND_Y - 115));

        } else if (level == 3) {
            bannerMessage = "Level 3: Al-Qobtan Cafeteria | Swat the One-Hit Flying Cockroaches!";
            enemies.add(new FlyingCockroach(540, GROUND_Y - 95, 420, 680));
            enemies.add(new FlyingCockroach(880, GROUND_Y - 150, 760, 1040));
            enemies.add(new FlyingCockroach(1220, GROUND_Y - 210, 1080, 1360));
            enemies.add(new FlyingCockroach(1560, GROUND_Y - 160, 1420, 1710));
            enemies.add(new FlyingCockroach(1840, GROUND_Y - 110, 1700, 1960));
            enemies.add(new FlyingCockroach(2130, GROUND_Y - 155, 1980, 2270));
            enemies.add(new FlyingCockroach(2480, GROUND_Y - 215, 2340, 2620));
            enemies.add(new FlyingCockroach(2820, GROUND_Y - 165, 2680, 2960));
            enemies.add(new FlyingCockroach(3360, GROUND_Y - 150, 3220, 3520));
            enemies.add(new FlyingCockroach(3720, GROUND_Y - 210, 3580, 3860));
            enemies.add(new FlyingCockroach(4060, GROUND_Y - 120, 3920, 4220));

            interactables.add(new LabInteractable(390, GROUND_Y - 46, LabInteractable.Type.TEXTBOOK,
                    "Al-Qobtan Menu: Double Espresso & Coding Fuel (+150 PTS)", true, false));
            interactables.add(new LabInteractable(890, GROUND_Y - 116, LabInteractable.Type.TEST_TUBES,
                    "Al-Qobtan Special Turkish Coffee: Restored +40 HP!", false, true));
            interactables.add(new LabInteractable(1550, GROUND_Y - 132, LabInteractable.Type.LAB_MICROSCOPE,
                    "Cafeteria Wi-Fi Router: 1-Hit Roaches cleared with RAM Swing! (+150 PTS)", true, false));
            interactables.add(new LabInteractable(2480, GROUND_Y - 190, LabInteractable.Type.TEST_TUBES,
                    "Iced Lemon Mint: Restored +40 HP!", false, true));
            interactables.add(new LabInteractable(3720, GROUND_Y - 186, LabInteractable.Type.TEXTBOOK,
                    "Captain's Diving Key: Dive into Davy Jones' Abyss next! (+150 PTS)", true, false));

            neoPowerUps.add(new NeoPowerUp(1225, GROUND_Y - 182));
            neoPowerUps.add(new NeoPowerUp(3370, GROUND_Y - 122));

        } else if (level == 4) {
            bannerMessage = "Level 4: Underwater Abyss - Davy Jones & His Fishmen Crew!";
            // Fishmen patrolling the ocean floor and sunken ship decks
            enemies.add(new FishmanEnemy(580, GROUND_Y, 450, 740));
            enemies.add(new FishmanEnemy(940, GROUND_Y - 75, 820, 1060));
            enemies.add(new FishmanEnemy(1290, GROUND_Y - 145, 1180, 1400));
            enemies.add(new FishmanEnemy(1640, GROUND_Y - 90, 1520, 1750));
            enemies.add(new FishmanEnemy(1880, GROUND_Y, 1720, 2020));
            enemies.add(new FishmanEnemy(2210, GROUND_Y - 78, 2090, 2330));
            enemies.add(new FishmanEnemy(2560, GROUND_Y - 148, 2450, 2680));
            enemies.add(new FishmanEnemy(2910, GROUND_Y - 92, 2800, 3020));
            enemies.add(new FishmanEnemy(3330, GROUND_Y - 82, 3210, 3450));
            // Boss: Mr. Davy Jones guarding the Abyss Exit!
            enemies.add(new DavyJonesBoss(3960, GROUND_Y, 3620, 4210));

            interactables.add(new LabInteractable(400, GROUND_Y - 46, LabInteractable.Type.TEXTBOOK,
                    "Sunken Logbook: Davy Jones commands all Fishmen in these waters (+150 PTS)", true, false));
            interactables.add(new LabInteractable(920, GROUND_Y - 120, LabInteractable.Type.TEST_TUBES,
                    "Abyssal Oxygen Bubble Vial: Restored +45 HP!", false, true));
            interactables.add(new LabInteractable(1620, GROUND_Y - 135, LabInteractable.Type.LAB_MICROSCOPE,
                    "Sonar Beacon: Black Lightning conducts powerfully underwater! (+150 PTS)", true, false));
            interactables.add(new LabInteractable(2550, GROUND_Y - 192, LabInteractable.Type.TEST_TUBES,
                    "Neptune's Coral Elixir: Restored +45 HP!", false, true));
            interactables.add(new LabInteractable(3320, GROUND_Y - 126, LabInteractable.Type.TEXTBOOK,
                    "Davy Jones' Locker Chart: Defeat Mr. Davy Jones ahead! (+150 PTS)", true, false));

            neoPowerUps.add(new NeoPowerUp(1290, GROUND_Y - 185));
            neoPowerUps.add(new NeoPowerUp(2910, GROUND_Y - 135));

        } else if (level == 5) {
            bannerMessage = "Level 5: Lunar Surface (Low Gravity) - Beware the 6-Armed Aliens!";
            // Strong 6-Armed Aliens on the Moon
            enemies.add(new SixArmedAlien(590, GROUND_Y, 450, 750));
            enemies.add(new SixArmedAlien(960, GROUND_Y - 85, 840, 1080));
            enemies.add(new SixArmedAlien(1320, GROUND_Y - 165, 1210, 1430));
            enemies.add(new SixArmedAlien(1680, GROUND_Y - 105, 1560, 1790));
            enemies.add(new SixArmedAlien(2250, GROUND_Y - 85, 2130, 2380));
            enemies.add(new SixArmedAlien(2620, GROUND_Y - 165, 2510, 2740));
            enemies.add(new SixArmedAlien(2980, GROUND_Y - 105, 2870, 3100));
            enemies.add(new SixArmedAlien(3530, GROUND_Y - 90, 3410, 3660));
            enemies.add(new SixArmedAlien(3900, GROUND_Y - 155, 3790, 4020));
            enemies.add(new SixArmedAlien(4120, GROUND_Y, 3950, 4230));

            interactables.add(new LabInteractable(410, GROUND_Y - 46, LabInteractable.Type.TEXTBOOK,
                    "Apollo Lunar Telemetry: Low gravity boosts jump hang-time! (+150 PTS)", true, false));
            interactables.add(new LabInteractable(950, GROUND_Y - 130, LabInteractable.Type.TEST_TUBES,
                    "Lunar Med-Pack: Restored +45 HP!", false, true));
            interactables.add(new LabInteractable(1670, GROUND_Y - 150, LabInteractable.Type.LAB_MICROSCOPE,
                    "Xenobiology Scan: 6-Armed Aliens have heavy armor—use combos! (+150 PTS)", true, false));
            interactables.add(new LabInteractable(2610, GROUND_Y - 210, LabInteractable.Type.TEST_TUBES,
                    "Cosmic Nano-Gel: Restored +45 HP!", false, true));
            interactables.add(new LabInteractable(3520, GROUND_Y - 134, LabInteractable.Type.TEXTBOOK,
                    "Re-Entry Coordinates: Return to the Riverside City! (+150 PTS)", true, false));

            neoPowerUps.add(new NeoPowerUp(1320, GROUND_Y - 205));
            neoPowerUps.add(new NeoPowerUp(3530, GROUND_Y - 135));

        } else if (level == 6) {
            bannerMessage = "Level 6: Riverside City Promenade | Dodge the Tuk-Tuks' Cigarettes!";
            // Tuk-Tuk Enemies driving along the riverfront and throwing lit cigarettes
            enemies.add(new TukTukEnemy(590, GROUND_Y, 440, 760));
            enemies.add(new TukTukEnemy(920, GROUND_Y - 68, 800, 1040));
            enemies.add(new TukTukEnemy(1270, GROUND_Y - 132, 1160, 1380));
            enemies.add(new TukTukEnemy(1620, GROUND_Y - 82, 1500, 1730));
            enemies.add(new TukTukEnemy(1830, GROUND_Y, 1680, 1950));
            enemies.add(new TukTukEnemy(2180, GROUND_Y - 70, 2050, 2300));
            enemies.add(new TukTukEnemy(2540, GROUND_Y - 135, 2420, 2650));
            enemies.add(new TukTukEnemy(2880, GROUND_Y - 84, 2770, 2990));
            enemies.add(new TukTukEnemy(3440, GROUND_Y - 72, 3320, 3570));
            enemies.add(new TukTukEnemy(3800, GROUND_Y - 135, 3690, 3910));
            enemies.add(new TukTukEnemy(4100, GROUND_Y, 3920, 4230));

            interactables.add(new LabInteractable(400, GROUND_Y - 46, LabInteractable.Type.TEXTBOOK,
                    "Nile Corniche Traffic Report: Watch out for drifting Tuk-Tuks! (+150 PTS)", true, false));
            interactables.add(new LabInteractable(910, GROUND_Y - 112, LabInteractable.Type.TEST_TUBES,
                    "Riverside Lupin & Lemon Cup: Restored +45 HP!", false, true));
            interactables.add(new LabInteractable(1610, GROUND_Y - 126, LabInteractable.Type.LAB_MICROSCOPE,
                    "City Transit Cam: Duck [S] or jump over Tuk-Tuk cigarettes! (+150 PTS)", true, false));
            interactables.add(new LabInteractable(2530, GROUND_Y - 180, LabInteractable.Type.TEST_TUBES,
                    "Fresh Mango Smoothie: Restored +45 HP!", false, true));
            interactables.add(new LabInteractable(3790, GROUND_Y - 180, LabInteractable.Type.TEXTBOOK,
                    "Sewer Manhole Blueprint: Final Boss Super Dario awaits below! (+150 PTS)", true, false));

            neoPowerUps.add(new NeoPowerUp(1270, GROUND_Y - 172));
            neoPowerUps.add(new NeoPowerUp(3440, GROUND_Y - 115));

        } else {
            bannerMessage = "Level 7: Underground Sewer Pipes - FINAL BOSS: SUPER DARIO!";
            // Sewer minions leading up to Final Boss Super Dario
            enemies.add(new MutatedFungi(580, GROUND_Y, 450, 740));
            enemies.add(new FlyingCockroach(920, GROUND_Y - 145, 790, 1060));
            enemies.add(new MutatedLizard(1260, GROUND_Y - 140, 1150, 1380));
            enemies.add(new FlyingCockroach(1610, GROUND_Y - 155, 1480, 1740));
            enemies.add(new MutatedFungi(2160, GROUND_Y - 74, 2040, 2280));
            enemies.add(new MutatedLizard(2510, GROUND_Y - 142, 2400, 2630));
            enemies.add(new FlyingCockroach(2850, GROUND_Y - 155, 2730, 2980));
            // FINAL BOSS: Super Dario (Red Shirt & Overalls Plumber)
            enemies.add(new SuperDarioBoss(3920, GROUND_Y, 3550, 4210));

            interactables.add(new LabInteractable(400, GROUND_Y - 46, LabInteractable.Type.TEXTBOOK,
                    "Sewer Maintenance Log: Super Dario guards the Main Pipe Exit (+150 PTS)", true, false));
            interactables.add(new LabInteractable(910, GROUND_Y - 118, LabInteractable.Type.TEST_TUBES,
                    "Super Mushroom Tonic: Restored +50 HP!", false, true));
            interactables.add(new LabInteractable(1600, GROUND_Y - 130, LabInteractable.Type.LAB_MICROSCOPE,
                    "Pipe Valve Terminal: Watch for Super Dario's ground-pounds & wrenches! (+150 PTS)", true, false));
            interactables.add(new LabInteractable(2510, GROUND_Y - 186, LabInteractable.Type.TEST_TUBES,
                    "Golden Star Elixir: Restored +50 HP!", false, true));
            interactables.add(new LabInteractable(3300, GROUND_Y - 128, LabInteractable.Type.TEXTBOOK,
                    "Final Battle: Defeat Super Dario to claim the Joy Boy title! (+150 PTS)", true, false));

            neoPowerUps.add(new NeoPowerUp(1260, GROUND_Y - 180));
            neoPowerUps.add(new NeoPowerUp(3310, GROUND_Y - 128));
        }
    }

    // ------------------------------------------------------------------
    // Fixed-step Update Loop
    // ------------------------------------------------------------------
    private void tick() {
        long now = System.nanoTime();
        double frameTime = (now - lastTime) / 1_000_000_000.0;
        lastTime = now;
        accumulator += Math.min(frameTime, 0.1);

        while (accumulator >= STEP) {
            if (screenMode == ScreenMode.PLAYING) {
                updateSimulation(STEP);
            } else if (screenMode == ScreenMode.CREDITS) {
                worldTime += STEP;
                creditsTimer += STEP;
            } else {
                worldTime += STEP;
            }
            jumpRequested = false;
            accumulator -= STEP;
        }
        repaint();
        Toolkit.getDefaultToolkit().sync();
    }

    private void updateSimulation(double dt) {
        worldTime += dt;
        if (shakeTimer > 0) shakeTimer = Math.max(0, shakeTimer - dt);
        if (bannerTimer > 0) bannerTimer = Math.max(0, bannerTimer - dt);
        if (matrixFreezeTimer > 0) matrixFreezeTimer = Math.max(0, matrixFreezeTimer - dt);

        if (gameOver || levelComplete) {
            updateParticles(dt);
            updateFloatingTexts(dt);
            return;
        }

        player.update(dt, leftDown, rightDown, jumpRequested, downDown, solids, WORLD_WIDTH);

        // Smooth horizontal camera following Fun Guy
        double targetCam = player.getX() - WIDTH * 0.38;
        targetCam = Math.max(0, Math.min(WORLD_WIDTH - WIDTH, targetCam));
        cameraX += (targetCam - cameraX) * (1.0 - Math.exp(-9.0 * dt));

        // Check Matrix Neo Power-Up Pickups
        for (NeoPowerUp pu : neoPowerUps) {
            if (!pu.collected && pu.getBounds().intersects(player.getHitbox())) {
                pu.collected = true;
                activateMatrixNeoPowerUp();
            }
        }

        // Check RAM Sword melee hits
        Rectangle2D.Double swordBox = player.getSwordHitbox();
        if (swordBox != null) {
            boolean hitAny = false;
            for (Enemy enemy : enemies) {
                if (!enemy.isDead() && swordBox.intersects(enemy.getHitbox())) {
                    int dmg = Math.min(enemy.hp, 45);
                    enemy.takeDamage(45, player.getX());
                    spawnImpactBurst(enemy.getX(), enemy.getCenterY(), new Color(0x38F9A5), 14);
                    floatingTexts.add(new FloatingText("-" + dmg + " RAM!", enemy.getX(), enemy.getTopY() - 8, new Color(0x52FFB8)));
                    score += 50;
                    hitAny = true;
                }
            }
            if (hitAny) {
                player.markSwordHitApplied();
                shakeTimer = 0.10;
            }
        }

        // Update Black Lightning bolts
        Iterator<LightningBolt> boltIt = bolts.iterator();
        while (boltIt.hasNext()) {
            LightningBolt b = boltIt.next();
            b.update(dt);
            if (b.isExpired()) {
                boltIt.remove();
            }
        }

        // Update Enemy Projectiles (Cigarettes, Tridents, Wrenches)
        Iterator<EnemyProjectile> projIt = enemyProjectiles.iterator();
        while (projIt.hasNext()) {
            EnemyProjectile proj = projIt.next();
            if (matrixFreezeTimer > 0) {
                proj.frozenTimer += dt;
                continue;
            }
            proj.update(dt);
            if (proj.getHitbox().intersects(player.getHitbox())) {
                if (!player.isInvulnerable()) {
                    player.takeDamage(proj.damage, proj.x);
                    shakeTimer = 0.12;
                    spawnImpactBurst(player.getX(), player.getCenterY(), new Color(0xFB923C), 10);
                    floatingTexts.add(new FloatingText("-" + proj.damage + " " + proj.hitLabel, player.getX(), player.getFeetY() - 140, new Color(0xFB923C)));
                }
                projIt.remove();
            } else if (proj.isExpired(WORLD_WIDTH)) {
                projIt.remove();
            }
        }

        // Update Enemies & Contact / Attack Damage
        boolean globalFrozen = matrixFreezeTimer > 0;
        Iterator<Enemy> enemyIt = enemies.iterator();
        while (enemyIt.hasNext()) {
            Enemy e = enemyIt.next();
            e.update(dt, player, solids, WORLD_WIDTH, enemyProjectiles, globalFrozen);
            if (!globalFrozen && !e.isDead() && e.canDamagePlayer() && e.getAttackHitbox().intersects(player.getHitbox())) {
                player.takeDamage(e.getDamage(), e.getX());
                e.onDealtDamage();
                shakeTimer = 0.14;
                spawnImpactBurst(player.getX(), player.getCenterY(), new Color(0xFF5E7E), 10);
                floatingTexts.add(new FloatingText("-" + e.getDamage() + " HP", player.getX(), player.getFeetY() - 145, new Color(0xFF6B6B)));
            }
            if (e.isReadyToRemove()) {
                score += e.getScoreValue();
                floatingTexts.add(new FloatingText("+" + e.getScoreValue(), e.getX(), e.getTopY(), new Color(0xFFE66D)));
                enemyIt.remove();
            }
        }

        updateParticles(dt);
        updateFloatingTexts(dt);

        if (player.isDead()) {
            gameOver = true;
        }

        // Require bosses (Davy Jones in Lvl 4, Super Dario in Lvl 7) to be defeated before exiting
        boolean bossAlive = false;
        for (Enemy e : enemies) {
            if (e.isBoss() && !e.isDead()) {
                bossAlive = true;
                break;
            }
        }

        if (teleporterZone.intersects(player.getHitbox()) && !bossAlive && enemies.size() <= 2) {
            triggerLevelComplete();
        }
    }

    /**
     * Balanced Neo Mode Power-Up:
     * - Eliminates ONLY the 2 closest enemies to Fun Guy (non-bosses, or deals heavy damage to a boss)
     * - Freezes ALL remaining enemies and projectiles in the Matrix for 6.5 seconds so combat stays fun & tactical!
     */
    private void activateMatrixNeoPowerUp() {
        player.activateNeoMode(6.5);
        matrixFreezeTimer = 6.5;
        shakeTimer = 0.22;
        bannerMessage = "NEO MODE! 2 CLOSEST FOES PURGED & ALL OTHERS FROZEN FOR 6.5s!";
        bannerTimer = 4.5;

        spawnImpactBurst(player.getX(), player.getCenterY(), new Color(0x00FF66), 36);
        floatingTexts.add(new FloatingText("THERE IS NO SPOON!", player.getX(), player.getFeetY() - 168, new Color(0x4ADE80)));

        // Sort living enemies by distance to Fun Guy
        List<Enemy> alive = new ArrayList<>();
        for (Enemy e : enemies) {
            if (!e.isDead()) alive.add(e);
        }
        alive.sort(Comparator.comparingDouble(e -> Point2D.distance(player.getX(), player.getCenterY(), e.getX(), e.getCenterY())));

        for (int i = 0; i < alive.size(); i++) {
            Enemy e = alive.get(i);
            if (i < 2) {
                if (e.isBoss()) {
                    e.takeDamage(95, player.getX());
                    e.applyFreeze(6.5);
                    spawnImpactBurst(e.getX(), e.getCenterY(), new Color(0x00FF66), 24);
                    floatingTexts.add(new FloatingText("-95 NEO STRIKE + FROZEN!", e.getX(), e.getTopY() - 14, new Color(0x4ADE80)));
                } else {
                    e.freezeAndEliminate(0.55);
                    spawnImpactBurst(e.getX(), e.getCenterY(), new Color(0x00FF66), 20);
                    floatingTexts.add(new FloatingText("SYSTEM PURGED!", e.getX(), e.getTopY() - 12, new Color(0x4ADE80)));
                }
            } else {
                e.applyFreeze(6.5);
                spawnImpactBurst(e.getX(), e.getCenterY(), new Color(0x38BDF8), 10);
                floatingTexts.add(new FloatingText("MATRIX FROZEN!", e.getX(), e.getTopY() - 12, new Color(0x7DD3FC)));
            }
        }
    }

    private void fireBlackLightning() {
        double dir = player.isFacingRight() ? 1.0 : -1.0;
        double startX = player.getX() + dir * 24;
        double startY = player.getCenterY() - 8;
        double maxRange = 370.0;

        Enemy primary = null;
        double bestDist = maxRange;
        for (Enemy e : enemies) {
            if (e.isDead()) continue;
            double dx = e.getX() - startX;
            double dy = Math.abs(e.getCenterY() - startY);
            if (dx * dir > 0 && Math.abs(dx) < bestDist && dy < 130) {
                bestDist = Math.abs(dx);
                primary = e;
            }
        }

        double endX = (primary != null) ? primary.getX() : (startX + dir * maxRange);
        double endY = (primary != null) ? primary.getCenterY() : (startY + (rng.nextDouble() - 0.5) * 18);

        bolts.add(new LightningBolt(startX, startY, endX, endY, 0.24));
        spawnImpactBurst(endX, endY, new Color(0x9D4EDD), 14);
        shakeTimer = 0.08;

        if (primary != null) {
            primary.takeDamage(35, startX);
            floatingTexts.add(new FloatingText("-35 ⚡", primary.getX(), primary.getTopY() - 10, new Color(0xC77DFF)));
            score += 40;

            int chained = 0;
            Enemy prev = primary;
            for (Enemy other : enemies) {
                if (other == primary || other.isDead()) continue;
                double dist = Point2D.distance(prev.getX(), prev.getCenterY(), other.getX(), other.getCenterY());
                if (dist <= 210.0) {
                    bolts.add(new LightningBolt(prev.getX(), prev.getCenterY(), other.getX(), other.getCenterY(), 0.22));
                    other.takeDamage(22, prev.getX());
                    spawnImpactBurst(other.getX(), other.getCenterY(), new Color(0x4CC9F0), 10);
                    floatingTexts.add(new FloatingText("-22 CHAIN!", other.getX(), other.getTopY() - 10, new Color(0x72EFDD)));
                    score += 30;
                    prev = other;
                    chained++;
                    if (chained >= 2) break;
                }
            }
        }
    }

    private void handleInteract() {
        player.triggerInteract();
        Rectangle2D.Double reach = new Rectangle2D.Double(player.getX() - 55, player.getFeetY() - 170, 110, 175);

        if (reach.intersects(teleporterZone)) {
            boolean bossAlive = false;
            for (Enemy e : enemies) {
                if (e.isBoss() && !e.isDead()) bossAlive = true;
            }
            if (bossAlive) {
                bannerMessage = "Defeat the Level Boss before entering the Exit Portal!";
                bannerTimer = 3.0;
                return;
            }
            triggerLevelComplete();
            return;
        }

        for (LabInteractable item : interactables) {
            if (!item.used && reach.intersects(item.getBounds())) {
                item.used = true;
                if (item.heals) {
                    player.heal(45);
                    spawnImpactBurst(item.x, item.y, new Color(0x52FFB8), 16);
                    floatingTexts.add(new FloatingText("+45 HP", item.x, item.y - 14, new Color(0x52FFB8)));
                } else {
                    notesCollected++;
                    score += 150;
                    spawnImpactBurst(item.x, item.y, new Color(0x4CC9F0), 16);
                    floatingTexts.add(new FloatingText("+150 DATA", item.x, item.y - 14, new Color(0x90E0EF)));
                }
                bannerMessage = item.message;
                bannerTimer = 4.0;
                return;
            }
        }
    }

    private void triggerLevelComplete() {
        levelComplete = true;
        score += 500;
        spawnImpactBurst(teleporterZone.getCenterX(), teleporterZone.getCenterY(), new Color(0x4CC9F0), 35);
    }

    private void spawnSwordWhooshParticles() {
        double dir = player.isFacingRight() ? 1.0 : -1.0;
        for (int i = 0; i < 10; i++) {
            double px = player.getX() + dir * (25 + rng.nextDouble() * 55);
            double py = player.getCenterY() + (rng.nextDouble() - 0.5) * 65;
            particles.add(new Particle(px, py, dir * (90 + rng.nextDouble() * 120), (rng.nextDouble() - 0.5) * 90,
                    0.26, 4.0, new Color(0x38F9A5)));
        }
    }

    private void spawnImpactBurst(double cx, double cy, Color col, int count) {
        for (int i = 0; i < count; i++) {
            double ang = rng.nextDouble() * Math.PI * 2;
            double spd = 60 + rng.nextDouble() * 190;
            particles.add(new Particle(cx, cy, Math.cos(ang) * spd, Math.sin(ang) * spd - 40,
                    0.35 + rng.nextDouble() * 0.25, 4.5, col));
        }
    }

    private void updateParticles(double dt) {
        Iterator<Particle> it = particles.iterator();
        while (it.hasNext()) {
            Particle p = it.next();
            p.update(dt);
            if (p.life <= 0) it.remove();
        }
    }

    private void updateFloatingTexts(double dt) {
        Iterator<FloatingText> it = floatingTexts.iterator();
        while (it.hasNext()) {
            FloatingText ft = it.next();
            ft.update(dt);
            if (ft.life <= 0) it.remove();
        }
    }

    // ------------------------------------------------------------------
    // Rendering
    // ------------------------------------------------------------------
    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g;
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        if (screenMode == ScreenMode.MAIN_MENU) {
            drawMainMenu(g2);
            return;
        }

        if (screenMode == ScreenMode.CREDITS) {
            drawCreditsScreen(g2);
            return;
        }

        AffineTransform rootTx = g2.getTransform();

        double sx = 0, sy = 0;
        if (shakeTimer > 0) {
            sx = (rng.nextDouble() - 0.5) * 7.0;
            sy = (rng.nextDouble() - 0.5) * 7.0;
        }
        g2.translate(-cameraX + sx, sy);

        // 1) Pre-rendered Level Environment
        g2.drawImage(staticLayer, 0, 0, null);

        // 2) Exit Teleporter
        drawTeleporter(g2);

        // 3) Matrix Neo Power-Ups
        for (NeoPowerUp pu : neoPowerUps) {
            pu.draw(g2, worldTime);
        }

        // 4) Interactive Props
        for (LabInteractable item : interactables) {
            item.draw(g2, worldTime, player);
        }

        // 5) Enemies & Projectiles
        for (Enemy enemy : enemies) {
            enemy.draw(g2, worldTime);
        }
        for (EnemyProjectile proj : enemyProjectiles) {
            proj.draw(g2, worldTime);
        }

        // 6) Fun Guy (Normal or Neo Matrix Outfit)
        player.draw(g2);

        // 7) Black Lightning arcs & Particles & Floating Combat Text
        for (LightningBolt bolt : bolts) {
            bolt.draw(g2);
        }
        for (Particle p : particles) {
            p.draw(g2);
        }
        for (FloatingText ft : floatingTexts) {
            ft.draw(g2);
        }

        g2.setTransform(rootTx);

        // Matrix Digital Rain Overlay when Neo Mode / Freeze is active
        if (player.isNeoMode() || matrixFreezeTimer > 0) {
            drawMatrixOverlay(g2);
        }

        // 8) Screen-space HUD & Overlays
        drawHUD(g2);

        if (gameOver) {
            drawOverlayScreen(g2, "GAME OVER",
                    "Fun Guy was defeated in " + getLevelShortName(currentLevel) + ".",
                    "Press R to Retry   |   Press M for Level Select", new Color(220, 55, 75));
        } else if (levelComplete) {
            String nextPrompt = (currentLevel < TOTAL_LEVELS)
                    ? "Press ENTER / N for Level " + (currentLevel + 1) + "   |   M: Main Menu"
                    : "FINAL BOSS SUPER DARIO DEFEATED!   Press ENTER for Credits!";
            drawOverlayScreen(g2, "LEVEL " + currentLevel + " COMPLETE!",
                    getLevelShortName(currentLevel) + " Cleared!   Score: " + score,
                    nextPrompt, new Color(56, 224, 150));
        }
    }

    private void drawMainMenu(Graphics2D g) {
        g.setPaint(new GradientPaint(0, 0, new Color(0x0B132B), 0, HEIGHT, new Color(0x1C2541)));
        g.fillRect(0, 0, WIDTH, HEIGHT);

        g.setFont(new Font("Monospaced", Font.BOLD, 12));
        for (int col = 24; col < WIDTH; col += 48) {
            int dropY = (int) ((worldTime * 65 + col * 13) % HEIGHT);
            g.setColor(new Color(56, 249, 165, 28));
            g.drawString((col % 96 == 0) ? "01" : "10", col, dropY);
        }

        g.setFont(new Font("SansSerif", Font.BOLD, 38));
        String title = "FUN GUY  //  JOY BOY EDITION";
        int tw = g.getFontMetrics().stringWidth(title);
        g.setColor(new Color(0x38F9A5));
        g.drawString(title, (WIDTH - tw) / 2, 62);

        g.setFont(new Font("SansSerif", Font.PLAIN, 14));
        String sub = "Select Any of the 7 Stages  (Click a Card, Press 1-7, or Use Arrows + Enter)";
        int sw = g.getFontMetrics().stringWidth(sub);
        g.setColor(new Color(0xCBD5E1));
        g.drawString(sub, (WIDTH - sw) / 2, 92);

        String[] lvlNames = {
                "Aethelgard University",
                "Mawqef Tanta - Kafr El-Zayat",
                "Al-Qobtan Cafeteria",
                "Underwater Abyss",
                "Lunar Surface (Moon)",
                "Riverside City",
                "Underground Sewers"
        };
        String[] lvlSub = {
                "Faculty of Science Garden",
                "Bus Station & Microbuses",
                "Night Lounge & Coffee House",
                "Sunken Reef & Shipwrecks",
                "Low-Gravity Moon Base",
                "River Corniche Promenade",
                "Deep Pipe Labyrinth"
        };
        String[] lvlEnemies = {
                "Foes: Fungi & Lizards",
                "Foes: Mini Drivers (Cigs)",
                "Foes: 1-Hit Flying Roaches",
                "Foes: Fishmen & Davy Jones",
                "Foes: 6-Armed Strong Aliens",
                "Foes: Tuk-Tuks (Cigs)",
                "BOSS: Super Dario (Plumber)"
        };
        Color[] accents = {
                new Color(0x38BDF8),
                new Color(0xFACC15),
                new Color(0xFB7185),
                new Color(0x2DD4BF),
                new Color(0xC084FC),
                new Color(0xFB923C),
                new Color(0xEF4444)
        };

        for (int i = 0; i < TOTAL_LEVELS; i++) {
            Rectangle card = menuCards[i];
            boolean selected = (menuSelection == i);

            g.setColor(selected ? new Color(30, 41, 68, 245) : new Color(20, 27, 46, 210));
            g.fill(new RoundRectangle2D.Double(card.x, card.y, card.width, card.height, 16, 16));

            g.setColor(selected ? accents[i] : new Color(71, 85, 105));
            g.setStroke(new BasicStroke(selected ? 3.0f : 1.4f));
            g.draw(new RoundRectangle2D.Double(card.x, card.y, card.width, card.height, 16, 16));

            g.setColor(new Color(accents[i].getRed(), accents[i].getGreen(), accents[i].getBlue(), 42));
            g.fill(new RoundRectangle2D.Double(card.x + 10, card.y + 10, card.width - 20, 32, 10, 10));

            g.setFont(new Font("Monospaced", Font.BOLD, 12));
            g.setColor(accents[i]);
            g.drawString("LEVEL " + (i + 1) + "  [" + (i + 1) + "]", card.x + 18, card.y + 31);

            g.setFont(new Font("SansSerif", Font.BOLD, 13));
            g.setColor(Color.WHITE);
            g.drawString(lvlNames[i], card.x + 14, card.y + 62);

            g.setFont(new Font("SansSerif", Font.PLAIN, 11));
            g.setColor(new Color(0x94A3B8));
            g.drawString(lvlSub[i], card.x + 14, card.y + 80);

            g.setFont(new Font("SansSerif", Font.BOLD, 11));
            g.setColor(new Color(0xE2E8F0));
            g.drawString(lvlEnemies[i], card.x + 14, card.y + 101);

            g.setColor(selected ? accents[i] : new Color(51, 65, 85));
            g.fill(new RoundRectangle2D.Double(card.x + 24, card.y + 112, card.width - 48, 24, 10, 10));
            g.setFont(new Font("SansSerif", Font.BOLD, 11));
            g.setColor(selected ? new Color(15, 23, 42) : Color.WHITE);
            String btnText = selected ? "▶ PLAY LEVEL " + (i + 1) : "SELECT";
            int bw = g.getFontMetrics().stringWidth(btnText);
            g.drawString(btnText, card.x + (card.width - bw) / 2, card.y + 128);
        }

        g.setFont(new Font("SansSerif", Font.BOLD, 12));
        String tip = "NEO MATRIX ORB: Eliminates the 2 closest enemies & freezes all others for 6.5s!";
        int tipW = g.getFontMetrics().stringWidth(tip);
        g.setColor(new Color(0x4ADE80));
        g.drawString(tip, (WIDTH - tipW) / 2, 476);

        g.setFont(new Font("SansSerif", Font.PLAIN, 12));
        String ctrl = "Controls:  A/D Move  |  Space Jump  |  S Duck  |  J RAM Sword  |  K Black Lightning  |  E Interact  |  M Menu";
        int cw = g.getFontMetrics().stringWidth(ctrl);
        g.setColor(new Color(0x94A3B8));
        g.drawString(ctrl, (WIDTH - cw) / 2, 506);
    }

    private void drawCreditsScreen(Graphics2D g) {
        g.setPaint(new GradientPaint(0, 0, new Color(0x090D16), 0, HEIGHT, new Color(0x1E1B4B)));
        g.fillRect(0, 0, WIDTH, HEIGHT);

        // Celebratory golden & emerald sparkles
        for (int i = 0; i < 45; i++) {
            double sx = (i * 97 + worldTime * 35) % WIDTH;
            double sy = (i * 61 + Math.sin(worldTime * 2 + i) * 30 + HEIGHT) % HEIGHT;
            g.setColor((i % 2 == 0) ? new Color(250, 204, 21, 140) : new Color(56, 249, 165, 140));
            g.fill(new Ellipse2D.Double(sx, sy, 5, 5));
        }

        g.setColor(new Color(15, 23, 42, 225));
        g.fill(new RoundRectangle2D.Double(110, 75, WIDTH - 220, HEIGHT - 150, 28, 28));
        g.setColor(new Color(0xFACC15));
        g.setStroke(new BasicStroke(3.0f));
        g.draw(new RoundRectangle2D.Double(110, 75, WIDTH - 220, HEIGHT - 150, 28, 28));

        g.setFont(new Font("SansSerif", Font.BOLD, 28));
        g.setColor(new Color(0x38F9A5));
        String h1 = "CONGRATULATIONS! ALL 7 LEVELS CLEARED!";
        g.drawString(h1, (WIDTH - g.getFontMetrics().stringWidth(h1)) / 2, 145);

        g.setFont(new Font("SansSerif", Font.BOLD, 30));
        g.setColor(new Color(0xFDE047));
        String mainCredit = "hope you enjoyed fun guy aka joy boy";
        g.drawString(mainCredit, (WIDTH - g.getFontMetrics().stringWidth(mainCredit)) / 2, 220);

        g.setFont(new Font("SansSerif", Font.PLAIN, 16));
        g.setColor(new Color(0xE2E8F0));
        String sub1 = "From Aethelgard University to Davy Jones' Abyss, the Moon, and Super Dario's Sewers!";
        g.drawString(sub1, (WIDTH - g.getFontMetrics().stringWidth(sub1)) / 2, 275);

        g.setFont(new Font("Monospaced", Font.BOLD, 18));
        g.setColor(new Color(0x7DD3FC));
        String sc = "FINAL SCORE: " + score;
        g.drawString(sc, (WIDTH - g.getFontMetrics().stringWidth(sc)) / 2, 325);

        g.setFont(new Font("SansSerif", Font.BOLD, 14));
        g.setColor(new Color(0x94A3B8));
        String prompt = "Press ENTER, SPACE, or Click Anywhere to Return to Main Menu";
        g.drawString(prompt, (WIDTH - g.getFontMetrics().stringWidth(prompt)) / 2, 385);
    }

    private void drawMatrixOverlay(Graphics2D g) {
        g.setColor(new Color(0, 35, 15, 36));
        g.fillRect(0, 0, WIDTH, HEIGHT);

        g.setFont(new Font("Monospaced", Font.BOLD, 13));
        String chars = "01アイウエオカキクケコNEO79";
        for (int col = 12; col < WIDTH; col += 34) {
            for (int row = 0; row < 5; row++) {
                int y = (int) ((worldTime * 210 + col * 19 + row * 108) % HEIGHT);
                char ch = chars.charAt((col + row + (int) (worldTime * 12)) % chars.length());
                g.setColor(row == 0 ? new Color(190, 255, 210, 165) : new Color(0, 255, 100, 90));
                g.drawString(String.valueOf(ch), col, y);
            }
        }
    }

    private String getLevelShortName(int lvl) {
        switch (lvl) {
            case 1: return "Aethelgard Science Garden";
            case 2: return "Mawqef Tanta - Kafr El-Zayat";
            case 3: return "Al-Qobtan Cafeteria";
            case 4: return "Underwater Abyss (Davy Jones)";
            case 5: return "Lunar Surface (Moon)";
            case 6: return "Riverside City";
            default: return "Underground Sewers (Super Dario)";
        }
    }

    private void drawTeleporter(Graphics2D g) {
        double cx = teleporterZone.getCenterX();
        double baseY = teleporterZone.y + teleporterZone.height;

        g.setColor(new Color(0x2B3348));
        g.fill(new RoundRectangle2D.Double(cx - 48, baseY - 134, 14, 134, 6, 6));
        g.fill(new RoundRectangle2D.Double(cx + 34, baseY - 134, 14, 134, 6, 6));
        g.fill(new RoundRectangle2D.Double(cx - 54, baseY - 142, 108, 16, 8, 8));

        double pulse = 0.85 + 0.15 * Math.sin(worldTime * 5.0);
        g.setPaint(new GradientPaint((float) cx, (float) (baseY - 125),
                new Color(114, 239, 221, (int) (175 * pulse)),
                (float) cx, (float) baseY,
                new Color(157, 78, 221, (int) (205 * pulse))));
        g.fill(new Ellipse2D.Double(cx - 34, baseY - 126, 68, 122));

        g.setColor(new Color(255, 255, 255, 190));
        g.setStroke(new BasicStroke(2.2f));
        double rW = 24 + 14 * Math.sin(worldTime * 4.0);
        g.draw(new Ellipse2D.Double(cx - rW, baseY - 82, rW * 2, 36));

        g.setFont(new Font("SansSerif", Font.BOLD, 11));
        g.setColor(Color.WHITE);
        g.drawString("EXIT PORTAL [E]", (int) cx - 44, (int) baseY - 148);
    }

    private void drawHUD(Graphics2D g) {
        g.setColor(new Color(18, 24, 38, 195));
        g.fill(new RoundRectangle2D.Double(14, 12, 330, 78, 14, 14));
        g.setColor(player.isNeoMode() ? new Color(0x00FF66) : new Color(255, 255, 255, 45));
        g.setStroke(new BasicStroke(player.isNeoMode() ? 2.0f : 1.3f));
        g.draw(new RoundRectangle2D.Double(14, 12, 330, 78, 14, 14));

        g.setFont(new Font("SansSerif", Font.BOLD, 12));
        g.setColor(player.isNeoMode() ? new Color(0x4ADE80) : Color.WHITE);
        String nameLabel = player.isNeoMode()
                ? String.format("NEO MODE (%.1fs)  HP: %d", player.getNeoTimer(), player.getHealth())
                : "FUN GUY  HP: " + player.getHealth() + "/" + player.getMaxHealth();
        g.drawString(nameLabel, 26, 31);

        g.setColor(new Color(45, 52, 72));
        g.fill(new RoundRectangle2D.Double(26, 37, 180, 13, 7, 7));
        double hpFrac = Math.max(0, (double) player.getHealth() / player.getMaxHealth());
        Color hpCol = player.isNeoMode() ? new Color(0x00FF66)
                : (hpFrac > 0.5 ? new Color(0x4ADE80) : (hpFrac > 0.25 ? new Color(0xFACC15) : new Color(0xF87171)));
        g.setColor(hpCol);
        g.fill(new RoundRectangle2D.Double(26, 37, 180 * hpFrac, 13, 7, 7));

        g.setFont(new Font("SansSerif", Font.BOLD, 12));
        g.setColor(new Color(0xFDE047));
        g.drawString("SCORE: " + score, 226, 31);
        g.setColor(new Color(0x7DD3FC));
        g.drawString("NOTES: " + notesCollected + "/3", 226, 48);

        drawCooldownBadge(g, 26, 60, 138, "[J] RAM SWORD", 1.0 - player.getSwordCooldownRatio(), new Color(0x38F9A5));
        drawCooldownBadge(g, 176, 60, 152, "[K] BLK LIGHTNING", 1.0 - player.getLightningCooldownRatio(), new Color(0xC084FC));

        // Top-right Level & Enemies Counter + Menu Shortcut
        g.setColor(new Color(18, 24, 38, 195));
        g.fill(new RoundRectangle2D.Double(WIDTH - 325, 12, 311, 56, 14, 14));
        g.setFont(new Font("SansSerif", Font.BOLD, 12));
        g.setColor(new Color(0xE2E8F0));
        g.drawString("LVL " + currentLevel + "/7: " + getLevelShortName(currentLevel), WIDTH - 312, 31);
        g.setFont(new Font("SansSerif", Font.PLAIN, 11));
        g.setColor(new Color(0x94A3B8));
        String freezeTag = matrixFreezeTimer > 0 ? String.format(" | FREEZE: %.1fs", matrixFreezeTimer) : "";
        g.drawString("Enemies Left: " + enemies.size() + freezeTag + " | [M] Menu", WIDTH - 312, 50);

        // Boss Health Bar at Top Center when Davy Jones or Super Dario is active!
        for (Enemy e : enemies) {
            if (e.isBoss() && !e.isDead()) {
                drawBossBar(g, e);
                break;
            }
        }

        if (bannerTimer > 0) {
            g.setFont(new Font("SansSerif", Font.BOLD, 13));
            int bw = g.getFontMetrics().stringWidth(bannerMessage) + 32;
            int bx = (WIDTH - bw) / 2;
            g.setColor(new Color(15, 23, 42, 215));
            g.fill(new RoundRectangle2D.Double(bx, 98, bw, 30, 12, 12));
            g.setColor(player.isNeoMode() ? new Color(0x00FF66) : new Color(0x38BDF8));
            g.draw(new RoundRectangle2D.Double(bx, 98, bw, 30, 12, 12));
            g.setColor(Color.WHITE);
            g.drawString(bannerMessage, bx + 16, 118);
        }

        g.setFont(new Font("SansSerif", Font.BOLD, 11));
        String controls = "A/D: Move   Space: Jump   S: Duck   J: RAM Sword   K: Black Lightning   E: Interact   1-7: Switch Level   M: Main Menu";
        g.setColor(new Color(0, 0, 0, 155));
        g.drawString(controls, 17, HEIGHT - 11);
        g.setColor(new Color(245, 248, 255));
        g.drawString(controls, 16, HEIGHT - 12);
    }

    private void drawBossBar(Graphics2D g, Enemy boss) {
        int bw = 340;
        int bx = (WIDTH - bw) / 2;
        int by = 468;
        g.setColor(new Color(15, 23, 42, 225));
        g.fill(new RoundRectangle2D.Double(bx - 12, by - 22, bw + 24, 40, 12, 12));
        g.setColor(new Color(0xEF4444));
        g.setStroke(new BasicStroke(1.8f));
        g.draw(new RoundRectangle2D.Double(bx - 12, by - 22, bw + 24, 40, 12, 12));

        g.setFont(new Font("SansSerif", Font.BOLD, 12));
        g.setColor(new Color(0xFCA5A5));
        g.drawString(boss.getBossTitle() + "  (" + boss.hp + "/" + boss.maxHp + " HP)", bx, by - 6);

        g.setColor(new Color(51, 65, 85));
        g.fill(new RoundRectangle2D.Double(bx, by, bw, 10, 5, 5));
        g.setColor(new Color(0xEF4444));
        g.fill(new RoundRectangle2D.Double(bx, by, bw * ((double) boss.hp / boss.maxHp), 10, 5, 5));
    }

    private void drawCooldownBadge(Graphics2D g, int x, int y, int w, String label, double readyFrac, Color activeColor) {
        g.setColor(new Color(38, 46, 66));
        g.fill(new RoundRectangle2D.Double(x, y, w, 20, 7, 7));
        g.setColor(readyFrac >= 0.99 ? activeColor : new Color(activeColor.getRed(), activeColor.getGreen(), activeColor.getBlue(), 110));
        g.fill(new RoundRectangle2D.Double(x, y, w * readyFrac, 20, 7, 7));
        g.setFont(new Font("SansSerif", Font.BOLD, 10));
        g.setColor(readyFrac >= 0.99 ? new Color(15, 23, 42) : Color.WHITE);
        g.drawString(label, x + 8, y + 14);
    }

    private void drawOverlayScreen(Graphics2D g, String title, String subtitle, String prompt, Color accent) {
        g.setColor(new Color(10, 14, 24, 195));
        g.fillRect(0, 0, WIDTH, HEIGHT);

        g.setColor(new Color(24, 32, 50, 240));
        g.fill(new RoundRectangle2D.Double(WIDTH / 2.0 - 280, HEIGHT / 2.0 - 110, 560, 220, 22, 22));
        g.setColor(accent);
        g.setStroke(new BasicStroke(2.5f));
        g.draw(new RoundRectangle2D.Double(WIDTH / 2.0 - 280, HEIGHT / 2.0 - 110, 560, 220, 22, 22));

        g.setFont(new Font("SansSerif", Font.BOLD, 34));
        g.setColor(accent);
        int tw = g.getFontMetrics().stringWidth(title);
        g.drawString(title, (WIDTH - tw) / 2, HEIGHT / 2 - 38);

        g.setFont(new Font("SansSerif", Font.PLAIN, 15));
        g.setColor(Color.WHITE);
        int sw = g.getFontMetrics().stringWidth(subtitle);
        g.drawString(subtitle, (WIDTH - sw) / 2, HEIGHT / 2 + 4);

        g.setFont(new Font("SansSerif", Font.BOLD, 15));
        g.setColor(new Color(0xFDE047));
        int pw = g.getFontMetrics().stringWidth(prompt);
        g.drawString(prompt, (WIDTH - pw) / 2, HEIGHT / 2 + 56);
    }

    // ==================================================================
    // Pre-rendered Level Environments (All 7 Worlds!)
    // ==================================================================
    private BufferedImage createWorldBackground(int level) {
        switch (level) {
            case 2: return createBusStationBackground();
            case 3: return createCafeteriaBackground();
            case 4: return createUnderwaterBackground();
            case 5: return createMoonBackground();
            case 6: return createRiversideCityBackground();
            case 7: return createSewerBackground();
            default: return createUniversityBackground();
        }
    }

    /** LEVEL 1: Aethelgard University - Faculty of Science Garden */
    private BufferedImage createUniversityBackground() {
        BufferedImage img = new BufferedImage(WORLD_WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        g.setPaint(new GradientPaint(0, 0, new Color(0x7CC6F8), 0, GROUND_Y, new Color(0xE8F7FF)));
        g.fillRect(0, 0, WORLD_WIDTH, HEIGHT);

        g.setColor(new Color(255, 244, 190, 95));
        g.fill(new Ellipse2D.Double(280, 28, 130, 130));
        g.setColor(new Color(255, 236, 140));
        g.fill(new Ellipse2D.Double(305, 53, 80, 80));

        for (int cx = 120; cx < WORLD_WIDTH; cx += 420) {
            drawCloud(g, cx, 55 + (cx % 3) * 28, 0.95);
        }

        drawHills(g, 365, 36, 0.006, 0.4, new Color(0xA4DCA9));
        drawHills(g, 400, 26, 0.009, 2.0, new Color(0x7EC88B));

        drawFacultyOfScienceBuilding(g, 340, GROUND_Y);
        drawFacultyOfScienceBuilding(g, 1780, GROUND_Y);
        drawFacultyOfScienceBuilding(g, 3260, GROUND_Y);

        int[] treeXs = {95, 700, 1140, 1440, 1720, 2340, 2680, 3050, 3620, 4120};
        for (int tx : treeXs) drawTree(g, tx, GROUND_Y);

        int[] bushXs = {240, 650, 910, 1390, 1690, 2120, 2600, 2970, 3580, 4040};
        for (int bx : bushXs) drawBush(g, bx, GROUND_Y);

        drawLabBench(g, 950, GROUND_Y - 78);
        drawLabBench(g, 1580, GROUND_Y - 95);
        drawLabBench(g, 2190, GROUND_Y - 56);
        drawLabBench(g, 3400, GROUND_Y - 70);

        for (Rectangle stair : stepBlocks) drawBrickBlock(g, stair);
        for (Rectangle plat : elevatedPlatforms) drawGrassPlatformBlock(g, plat);

        g.setPaint(new GradientPaint(0, GROUND_Y, new Color(0x9A6B45), 0, HEIGHT, new Color(0x6B462B)));
        g.fillRect(0, GROUND_Y, WORLD_WIDTH, HEIGHT - GROUND_Y);
        g.setColor(new Color(0, 0, 0, 28));
        for (int x = 0; x < WORLD_WIDTH; x += 64) {
            g.fillRect(x + ((x / 64) % 2) * 20, GROUND_Y + 38, 36, 6);
            g.fillRect(x + 24 - ((x / 64) % 2) * 12, GROUND_Y + 64, 28, 6);
        }
        g.setColor(new Color(0x56B35C));
        g.fillRect(0, GROUND_Y, WORLD_WIDTH, 14);
        g.setColor(new Color(0x82DA88));
        g.fillRect(0, GROUND_Y, WORLD_WIDTH, 5);
        g.setColor(new Color(0x3F8F47));
        g.fillRect(0, GROUND_Y + 14, WORLD_WIDTH, 3);
        g.setColor(new Color(0x56B35C));
        for (int x = 4; x < WORLD_WIDTH; x += 16) {
            Path2D.Double tuft = new Path2D.Double();
            tuft.moveTo(x, GROUND_Y + 14);
            tuft.lineTo(x + 4, GROUND_Y + 22);
            tuft.lineTo(x + 8, GROUND_Y + 14);
            tuft.closePath();
            g.fill(tuft);
        }

        g.dispose();
        return img;
    }

    /** LEVEL 2: Mawqef Tanta - Kafr El-Zayat Bus Station */
    private BufferedImage createBusStationBackground() {
        BufferedImage img = new BufferedImage(WORLD_WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        g.setPaint(new GradientPaint(0, 0, new Color(0xF59E0B), 0, GROUND_Y, new Color(0xFEF3C7)));
        g.fillRect(0, 0, WORLD_WIDTH, HEIGHT);

        for (int bx = 0; bx < WORLD_WIDTH; bx += 190) {
            int bh = 130 + ((bx / 190) % 3) * 45;
            g.setColor(new Color(217, 135, 65, 95));
            g.fillRect(bx, GROUND_Y - bh, 155, bh);
        }

        int[] signXs = {260, 1250, 2250, 3300};
        for (int sx : signXs) {
            g.setColor(new Color(0x334155));
            g.fillRect(sx, GROUND_Y - 255, 14, 255);
            g.fillRect(sx + 340, GROUND_Y - 255, 14, 255);

            g.setColor(new Color(0x1E3A8A));
            g.fill(new RoundRectangle2D.Double(sx - 20, GROUND_Y - 275, 394, 26, 8, 8));

            g.setColor(new Color(0x0F172A));
            g.fill(new RoundRectangle2D.Double(sx + 35, GROUND_Y - 242, 284, 52, 10, 10));
            g.setColor(new Color(0x38BDF8));
            g.setStroke(new BasicStroke(2f));
            g.draw(new RoundRectangle2D.Double(sx + 35, GROUND_Y - 242, 284, 52, 10, 10));

            g.setFont(new Font("SansSerif", Font.BOLD, 16));
            g.setColor(new Color(0xFACC15));
            g.drawString("موقف طنطا - كفر الزيات", sx + 92, GROUND_Y - 218);
            g.setFont(new Font("Monospaced", Font.BOLD, 11));
            g.setColor(Color.WHITE);
            g.drawString("TANTA <-> KAFR EL-ZAYAT TERMINAL", sx + 66, GROUND_Y - 199);
        }

        int[] busXs = {460, 1020, 1680, 2480, 2940, 3760};
        for (int bx : busXs) drawMicrobus(g, bx, GROUND_Y);

        for (int lx = 140; lx < WORLD_WIDTH; lx += 520) {
            g.setColor(new Color(0x475569));
            g.fillRect(lx, GROUND_Y - 220, 8, 220);
            g.fillRect(lx, GROUND_Y - 220, 38, 6);
            g.setColor(new Color(254, 240, 138, 170));
            g.fill(new Ellipse2D.Double(lx + 24, GROUND_Y - 216, 22, 12));
        }

        for (Rectangle step : stepBlocks) {
            g.setColor(new Color(0x94A3B8));
            g.fillRect(step.x, step.y, step.width, step.height);
            g.setColor(new Color(0xFACC15));
            g.fillRect(step.x, step.y, step.width, 6);
            g.setColor(new Color(0x334155));
            g.drawRect(step.x, step.y, step.width, step.height);
        }
        for (Rectangle plat : elevatedPlatforms) {
            g.setColor(new Color(0x334155));
            g.fill(new RoundRectangle2D.Double(plat.x, plat.y, plat.width, plat.height, 6, 6));
            g.setColor(new Color(0x38BDF8));
            g.fillRect(plat.x + 2, plat.y, plat.width - 4, 5);
        }

        g.setColor(new Color(0x272B36));
        g.fillRect(0, GROUND_Y, WORLD_WIDTH, HEIGHT - GROUND_Y);
        for (int cx = 0; cx < WORLD_WIDTH; cx += 40) {
            g.setColor(((cx / 40) % 2 == 0) ? new Color(0xFACC15) : new Color(0x111827));
            g.fillRect(cx, GROUND_Y, 40, 12);
        }
        g.setColor(new Color(255, 255, 255, 165));
        for (int rx = 20; rx < WORLD_WIDTH; rx += 95) {
            g.fillRect(rx, GROUND_Y + 42, 52, 7);
        }

        g.dispose();
        return img;
    }

    private void drawMicrobus(Graphics2D g, int x, int groundY) {
        int w = 185;
        int h = 84;
        int topY = groundY - h - 10;

        g.setColor(new Color(0xF8FAFC));
        g.fill(new RoundRectangle2D.Double(x, topY, w, h, 20, 20));
        g.setColor(new Color(0x334155));
        g.setStroke(new BasicStroke(2f));
        g.draw(new RoundRectangle2D.Double(x, topY, w, h, 20, 20));

        g.setColor(new Color(0x0284C7));
        g.fillRect(x + 4, topY + 46, w - 8, 14);
        g.setColor(new Color(0xF97316));
        g.fillRect(x + 4, topY + 60, w - 8, 6);

        g.setColor(new Color(0x38BDF8));
        for (int wx = x + 16; wx < x + w - 45; wx += 36) {
            g.fill(new RoundRectangle2D.Double(wx, topY + 12, 28, 24, 6, 6));
        }
        g.fill(new RoundRectangle2D.Double(x + w - 34, topY + 12, 24, 28, 8, 8));

        g.setColor(new Color(0x1E293B));
        g.fill(new Ellipse2D.Double(x + 26, groundY - 26, 28, 28));
        g.fill(new Ellipse2D.Double(x + w - 54, groundY - 26, 28, 28));
        g.setColor(new Color(0xCBD5E1));
        g.fill(new Ellipse2D.Double(x + 34, groundY - 18, 12, 12));
        g.fill(new Ellipse2D.Double(x + w - 46, groundY - 18, 12, 12));
    }

    /** LEVEL 3: Al-Qobtan Cafeteria (كافيتيريا القبطان) */
    private BufferedImage createCafeteriaBackground() {
        BufferedImage img = new BufferedImage(WORLD_WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        g.setPaint(new GradientPaint(0, 0, new Color(0x2C1810), 0, GROUND_Y, new Color(0x5C3A21)));
        g.fillRect(0, 0, WORLD_WIDTH, HEIGHT);

        g.setColor(new Color(0x3E2315));
        for (int wx = 0; wx < WORLD_WIDTH; wx += 140) {
            g.fillRect(wx + 10, 40, 120, GROUND_Y - 50);
            g.setColor(new Color(0x784B2A));
            g.drawRect(wx + 10, 40, 120, GROUND_Y - 50);
            g.setColor(new Color(0x3E2315));
        }

        for (int lx = 180; lx < WORLD_WIDTH; lx += 310) {
            g.setColor(new Color(0x1C1917));
            g.fillRect(lx, 0, 3, 68);
            g.setColor(new Color(251, 191, 36, 45));
            Path2D.Double cone = new Path2D.Double();
            cone.moveTo(lx - 14, 78);
            cone.lineTo(lx + 17, 78);
            cone.lineTo(lx + 85, GROUND_Y);
            cone.lineTo(lx - 82, GROUND_Y);
            cone.closePath();
            g.fill(cone);

            g.setColor(new Color(0xB45309));
            g.fill(new Arc2D.Double(lx - 18, 62, 36, 26, 0, 180, Arc2D.CHORD));
            g.setColor(new Color(0xFEF08A));
            g.fill(new Ellipse2D.Double(lx - 7, 72, 14, 10));
        }

        int[] signXs = {280, 1320, 2320, 3420};
        for (int sx : signXs) {
            g.setColor(new Color(0x1E1B18));
            g.fill(new RoundRectangle2D.Double(sx, 86, 310, 66, 16, 16));
            g.setColor(new Color(0xF59E0B));
            g.setStroke(new BasicStroke(2.6f));
            g.draw(new RoundRectangle2D.Double(sx, 86, 310, 66, 16, 16));

            g.setColor(new Color(0x38BDF8));
            g.draw(new Ellipse2D.Double(sx + 20, 102, 34, 34));
            g.drawLine(sx + 37, 96, sx + 37, 142);
            g.drawLine(sx + 14, 119, sx + 60, 119);

            g.setFont(new Font("SansSerif", Font.BOLD, 20));
            g.setColor(new Color(0xFDE047));
            g.drawString("كافيتيريا القبطان", sx + 96, 118);
            g.setFont(new Font("Monospaced", Font.BOLD, 11));
            g.setColor(new Color(0x7DD3FC));
            g.drawString("AL-QOBTAN CAFETERIA & LOUNGE", sx + 74, 138);
        }

        int[] tableXs = {460, 960, 1620, 2180, 2760, 3550, 4050};
        for (int tx : tableXs) {
            g.setColor(new Color(0x29170E));
            g.fillRect(tx - 4, GROUND_Y - 46, 8, 46);
            g.fillRect(tx - 24, GROUND_Y - 6, 48, 6);
            g.setColor(new Color(0x92400E));
            g.fill(new RoundRectangle2D.Double(tx - 38, GROUND_Y - 52, 76, 9, 5, 5));
            g.setColor(Color.WHITE);
            g.fillRect(tx - 6, GROUND_Y - 62, 12, 10);
        }

        for (Rectangle step : stepBlocks) {
            g.setColor(new Color(0x78350F));
            g.fillRect(step.x, step.y, step.width, step.height);
            g.setColor(new Color(0xF59E0B));
            g.fillRect(step.x, step.y, step.width, 4);
            g.setColor(new Color(0x451A03));
            g.drawRect(step.x, step.y, step.width, step.height);
        }
        for (Rectangle plat : elevatedPlatforms) {
            g.setColor(new Color(0x78350F));
            g.fill(new RoundRectangle2D.Double(plat.x, plat.y, plat.width, plat.height, 8, 8));
            g.setColor(new Color(0xFBBF24));
            g.fillRect(plat.x + 2, plat.y, plat.width - 4, 4);
        }

        g.setColor(new Color(0x1C1917));
        g.fillRect(0, GROUND_Y, WORLD_WIDTH, HEIGHT - GROUND_Y);
        for (int tx = 0; tx < WORLD_WIDTH; tx += 45) {
            g.setColor(((tx / 45) % 2 == 0) ? new Color(0xD6D3D1) : new Color(0x44403C));
            g.fillRect(tx, GROUND_Y, 45, 16);
        }

        g.dispose();
        return img;
    }

    /** LEVEL 4: Underwater Abyss - Davy Jones' Domain */
    private BufferedImage createUnderwaterBackground() {
        BufferedImage img = new BufferedImage(WORLD_WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        // Deep ocean gradient
        g.setPaint(new GradientPaint(0, 0, new Color(0x0369A1), 0, GROUND_Y, new Color(0x082F49)));
        g.fillRect(0, 0, WORLD_WIDTH, HEIGHT);

        // Sunbeams filtering through ocean surface
        for (int rx = 140; rx < WORLD_WIDTH; rx += 380) {
            g.setColor(new Color(125, 211, 252, 26));
            Path2D.Double ray = new Path2D.Double();
            ray.moveTo(rx, 0);
            ray.lineTo(rx + 90, 0);
            ray.lineTo(rx + 220, GROUND_Y);
            ray.lineTo(rx - 40, GROUND_Y);
            ray.closePath();
            g.fill(ray);
        }

        // Distant underwater shipwrecks & rock arches
        int[] wreckXs = {420, 1750, 3550};
        for (int wx : wreckXs) {
            g.setColor(new Color(12, 74, 110, 155));
            Path2D.Double hull = new Path2D.Double();
            hull.moveTo(wx, GROUND_Y - 120);
            hull.lineTo(wx + 240, GROUND_Y - 85);
            hull.lineTo(wx + 200, GROUND_Y);
            hull.lineTo(wx + 30, GROUND_Y);
            hull.closePath();
            g.fill(hull);
            g.fillRect(wx + 115, GROUND_Y - 230, 10, 140);
        }

        // Seaweed & Coral reefs
        for (int sx = 80; sx < WORLD_WIDTH; sx += 160) {
            g.setColor(new Color(0x0D9488));
            for (int blade = 0; blade < 3; blade++) {
                int bx = sx + blade * 12;
                Path2D.Double kelp = new Path2D.Double();
                kelp.moveTo(bx, GROUND_Y);
                kelp.quadTo(bx - 12, GROUND_Y - 35, bx + 6, GROUND_Y - 70);
                kelp.quadTo(bx + 16, GROUND_Y - 35, bx + 6, GROUND_Y);
                kelp.closePath();
                g.fill(kelp);
            }
            if (sx % 320 == 80) {
                g.setColor(new Color(0xF43F5E));
                g.fill(new Ellipse2D.Double(sx + 48, GROUND_Y - 24, 34, 26));
            }
        }

        // Rising water bubbles
        g.setColor(new Color(186, 230, 253, 85));
        for (int bx = 50; bx < WORLD_WIDTH; bx += 95) {
            int by = 60 + ((bx * 7) % 340);
            int r = 6 + (bx % 9);
            g.draw(new Ellipse2D.Double(bx, by, r, r));
        }

        // Sunken Wood & Coral Platforms
        for (Rectangle step : stepBlocks) {
            g.setColor(new Color(0x115E59));
            g.fillRect(step.x, step.y, step.width, step.height);
            g.setColor(new Color(0x2DD4BF));
            g.fillRect(step.x, step.y, step.width, 5);
        }
        for (Rectangle plat : elevatedPlatforms) {
            g.setColor(new Color(0x134E4A));
            g.fill(new RoundRectangle2D.Double(plat.x, plat.y, plat.width, plat.height, 8, 8));
            g.setColor(new Color(0x5EEAD4));
            g.fillRect(plat.x + 2, plat.y, plat.width - 4, 4);
        }

        // Ocean Sandy Floor
        g.setPaint(new GradientPaint(0, GROUND_Y, new Color(0xD97706), 0, HEIGHT, new Color(0x78350F)));
        g.fillRect(0, GROUND_Y, WORLD_WIDTH, HEIGHT - GROUND_Y);
        g.setColor(new Color(0xFBBF24));
        g.fillRect(0, GROUND_Y, WORLD_WIDTH, 10);

        g.dispose();
        return img;
    }

    /** LEVEL 5: Lunar Surface (Moon) */
    private BufferedImage createMoonBackground() {
        BufferedImage img = new BufferedImage(WORLD_WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        // Deep outer space sky
        g.setPaint(new GradientPaint(0, 0, new Color(0x020617), 0, GROUND_Y, new Color(0x0F172A)));
        g.fillRect(0, 0, WORLD_WIDTH, HEIGHT);

        // Twinkling stars
        Random starRng = new Random(101);
        for (int i = 0; i < 240; i++) {
            int sx = starRng.nextInt(WORLD_WIDTH);
            int sy = starRng.nextInt(GROUND_Y - 30);
            int size = (i % 5 == 0) ? 3 : 2;
            g.setColor(new Color(255, 255, 255, 140 + starRng.nextInt(115)));
            g.fillRect(sx, sy, size, size);
        }

        // Giant Earth & Saturn rising in the lunar sky
        g.setColor(new Color(0x2563EB));
        g.fill(new Ellipse2D.Double(460, 48, 110, 110));
        g.setColor(new Color(0x22C55E));
        g.fill(new Ellipse2D.Double(485, 72, 42, 34));
        g.fill(new Ellipse2D.Double(520, 105, 32, 26));
        g.setColor(new Color(255, 255, 255, 110));
        g.draw(new Ellipse2D.Double(456, 44, 118, 118));

        // Distant Moon Mountains
        drawHills(g, 385, 42, 0.005, 1.1, new Color(0x1E293B));
        drawHills(g, 412, 28, 0.008, 2.7, new Color(0x334155));

        // Lunar Research Domes & Antenna Towers
        int[] baseXs = {1350, 3100};
        for (int bx : baseXs) {
            g.setColor(new Color(0x475569));
            g.fill(new Arc2D.Double(bx, GROUND_Y - 110, 180, 160, 0, 180, Arc2D.CHORD));
            g.setColor(new Color(0x38BDF8));
            g.fill(new RoundRectangle2D.Double(bx + 45, GROUND_Y - 68, 90, 26, 10, 10));
        }

        // Metallic Space Platforms
        for (Rectangle step : stepBlocks) {
            g.setColor(new Color(0x64748B));
            g.fillRect(step.x, step.y, step.width, step.height);
            g.setColor(new Color(0xC084FC));
            g.fillRect(step.x, step.y, step.width, 5);
        }
        for (Rectangle plat : elevatedPlatforms) {
            g.setColor(new Color(0x475569));
            g.fill(new RoundRectangle2D.Double(plat.x, plat.y, plat.width, plat.height, 8, 8));
            g.setColor(new Color(0xE879F9));
            g.fillRect(plat.x + 2, plat.y, plat.width - 4, 4);
        }

        // Cratered Lunar Regolith Floor
        g.setPaint(new GradientPaint(0, GROUND_Y, new Color(0x94A3B8), 0, HEIGHT, new Color(0x475569)));
        g.fillRect(0, GROUND_Y, WORLD_WIDTH, HEIGHT - GROUND_Y);
        g.setColor(new Color(0xCBD5E1));
        g.fillRect(0, GROUND_Y, WORLD_WIDTH, 8);
        g.setColor(new Color(0x334155));
        for (int cx = 70; cx < WORLD_WIDTH; cx += 210) {
            g.fill(new Ellipse2D.Double(cx, GROUND_Y + 18, 68, 18));
        }

        g.dispose();
        return img;
    }

    /** LEVEL 6: Riverside City Promenade */
    private BufferedImage createRiversideCityBackground() {
        BufferedImage img = new BufferedImage(WORLD_WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        // Golden sunset sky over the river
        g.setPaint(new GradientPaint(0, 0, new Color(0x1D4ED8), 0, GROUND_Y, new Color(0xFDBA74)));
        g.fillRect(0, 0, WORLD_WIDTH, HEIGHT);

        // City Skyline Buildings in the distance
        for (int bx = 0; bx < WORLD_WIDTH; bx += 165) {
            int bh = 140 + ((bx / 165) % 4) * 42;
            g.setColor(new Color(30, 41, 59, 175));
            g.fillRect(bx, GROUND_Y - 55 - bh, 140, bh);
            g.setColor(new Color(253, 224, 71, 130));
            for (int wy = GROUND_Y - 45 - bh; wy < GROUND_Y - 75; wy += 24) {
                for (int wx = bx + 16; wx < bx + 120; wx += 26) {
                    g.fillRect(wx, wy, 12, 12);
                }
            }
        }

        // Shimmering Blue River running along the background promenade
        g.setPaint(new GradientPaint(0, GROUND_Y - 62, new Color(0x0284C7), 0, GROUND_Y, new Color(0x0369A1)));
        g.fillRect(0, GROUND_Y - 62, WORLD_WIDTH, 62);
        g.setColor(new Color(186, 230, 253, 140));
        for (int wx = 20; wx < WORLD_WIDTH; wx += 110) {
            g.fillRect(wx, GROUND_Y - 44, 55, 4);
            g.fillRect(wx + 30, GROUND_Y - 22, 45, 4);
        }

        // River Corniche Stone Balustrade Railing
        g.setColor(new Color(0xE2E8F0));
        g.fillRect(0, GROUND_Y - 34, WORLD_WIDTH, 7);
        for (int px = 0; px < WORLD_WIDTH; px += 36) {
            g.fillRect(px, GROUND_Y - 34, 8, 34);
        }

        // City Platforms
        for (Rectangle step : stepBlocks) {
            g.setColor(new Color(0x64748B));
            g.fillRect(step.x, step.y, step.width, step.height);
            g.setColor(new Color(0xFB923C));
            g.fillRect(step.x, step.y, step.width, 5);
        }
        for (Rectangle plat : elevatedPlatforms) {
            g.setColor(new Color(0x334155));
            g.fill(new RoundRectangle2D.Double(plat.x, plat.y, plat.width, plat.height, 8, 8));
            g.setColor(new Color(0x38BDF8));
            g.fillRect(plat.x + 2, plat.y, plat.width - 4, 4);
        }

        // Riverside Corniche Asphalt & Paved Sidewalk
        g.setColor(new Color(0x1E293B));
        g.fillRect(0, GROUND_Y, WORLD_WIDTH, HEIGHT - GROUND_Y);
        g.setColor(new Color(0xCBD5E1));
        g.fillRect(0, GROUND_Y, WORLD_WIDTH, 12);
        g.setColor(new Color(250, 204, 21, 180));
        for (int rx = 30; rx < WORLD_WIDTH; rx += 100) {
            g.fillRect(rx, GROUND_Y + 42, 54, 6);
        }

        g.dispose();
        return img;
    }

    /** LEVEL 7: Underground Sewer Pipes - Super Dario's Lair */
    private BufferedImage createSewerBackground() {
        BufferedImage img = new BufferedImage(WORLD_WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        // Dark mossy underground brick tunnel
        g.setPaint(new GradientPaint(0, 0, new Color(0x0F172A), 0, GROUND_Y, new Color(0x1E293B)));
        g.fillRect(0, 0, WORLD_WIDTH, HEIGHT);

        // Brick wall texture
        g.setColor(new Color(51, 65, 85, 85));
        for (int y = 20; y < GROUND_Y; y += 32) {
            int offset = ((y / 32) % 2) * 32;
            for (int x = -offset; x < WORLD_WIDTH; x += 64) {
                g.drawRect(x, y, 64, 32);
            }
        }

        // Iconic Giant Green Warp Pipes along the background & ceiling
        for (int px = 220; px < WORLD_WIDTH; px += 460) {
            // Floor pipe
            g.setColor(new Color(0x15803D));
            g.fillRect(px, GROUND_Y - 95, 58, 95);
            g.setColor(new Color(0x22C55E));
            g.fillRect(px + 8, GROUND_Y - 95, 12, 95);
            g.setColor(new Color(0x166534));
            g.fill(new RoundRectangle2D.Double(px - 6, GROUND_Y - 115, 70, 22, 6, 6));
            g.setColor(new Color(0x052E16));
            g.setStroke(new BasicStroke(2f));
            g.draw(new RoundRectangle2D.Double(px - 6, GROUND_Y - 115, 70, 22, 6, 6));

            // Overhead horizontal sewer pipe
            g.setColor(new Color(0x334155));
            g.fillRect(0, 46, WORLD_WIDTH, 18);
        }

        // Sewer Platforms
        for (Rectangle step : stepBlocks) {
            g.setColor(new Color(0x15803D));
            g.fillRect(step.x, step.y, step.width, step.height);
            g.setColor(new Color(0x4ADE80));
            g.fillRect(step.x, step.y, step.width, 5);
        }
        for (Rectangle plat : elevatedPlatforms) {
            g.setColor(new Color(0x166534));
            g.fill(new RoundRectangle2D.Double(plat.x, plat.y, plat.width, plat.height, 8, 8));
            g.setColor(new Color(0x4ADE80));
            g.fillRect(plat.x + 2, plat.y, plat.width - 4, 4);
        }

        // Sewer Stone Walkway + Toxic Emerald Stream below
        g.setColor(new Color(0x334155));
        g.fillRect(0, GROUND_Y, WORLD_WIDTH, HEIGHT - GROUND_Y);
        g.setColor(new Color(0x22C55E));
        g.fillRect(0, GROUND_Y, WORLD_WIDTH, 10);
        g.setColor(new Color(0x10B981));
        g.fillRect(0, GROUND_Y + 46, WORLD_WIDTH, HEIGHT - GROUND_Y - 46);

        g.dispose();
        return img;
    }

    private void drawFacultyOfScienceBuilding(Graphics2D g, int x, int groundY) {
        int w = 310;
        int h = 235;
        int topY = groundY - h;

        g.setColor(new Color(0xE8E4D8));
        g.fillRect(x, topY, w, h);
        g.setColor(new Color(0xB8B2A2));
        g.setStroke(new BasicStroke(2f));
        g.drawRect(x, topY, w, h);

        Path2D.Double roof = new Path2D.Double();
        roof.moveTo(x - 14, topY);
        roof.lineTo(x + w / 2.0, topY - 46);
        roof.lineTo(x + w + 14, topY);
        roof.closePath();
        g.setColor(new Color(0x6D7B92));
        g.fill(roof);
        g.setColor(new Color(0x475266));
        g.draw(roof);

        g.setColor(new Color(0x28344B));
        g.fill(new RoundRectangle2D.Double(x + 42, topY + 14, w - 84, 34, 8, 8));
        g.setColor(new Color(0xF8FAFC));
        g.setFont(new Font("SansSerif", Font.BOLD, 11));
        g.drawString("AETHELGARD UNIVERSITY", x + 78, topY + 28);
        g.setColor(new Color(0x7DD3FC));
        g.setFont(new Font("Monospaced", Font.BOLD, 11));
        g.drawString("FACULTY OF SCIENCE  [SCI_BLDG_01]", x + 52, topY + 42);

        for (int row = 0; row < 2; row++) {
            for (int col = 0; col < 4; col++) {
                int wx = x + 28 + col * 68;
                int wy = topY + 62 + row * 68;
                g.setColor(new Color(0x93C5FD));
                g.fill(new RoundRectangle2D.Double(wx, wy, 42, 48, 16, 16));
                g.setColor(new Color(0x475569));
                g.setStroke(new BasicStroke(2f));
                g.draw(new RoundRectangle2D.Double(wx, wy, 42, 48, 16, 16));
                g.drawLine(wx + 21, wy, wx + 21, wy + 48);
                g.drawLine(wx, wy + 24, wx + 42, wy + 24);
            }
        }

        g.setColor(new Color(0x5C4033));
        g.fill(new RoundRectangle2D.Double(x + w / 2 - 26, groundY - 56, 52, 56, 10, 10));
        g.setColor(new Color(0x332219));
        g.draw(new RoundRectangle2D.Double(x + w / 2 - 26, groundY - 56, 52, 56, 10, 10));
    }

    private void drawTree(Graphics2D g, int x, int groundY) {
        g.setColor(new Color(0x6F4E37));
        g.fillRect(x - 10, groundY - 95, 20, 95);
        g.setColor(new Color(0x4E3624));
        g.drawRect(x - 10, groundY - 95, 20, 95);

        g.setColor(new Color(0x3D994B));
        g.fill(new Ellipse2D.Double(x - 54, groundY - 165, 108, 86));
        g.setColor(new Color(0x55B862));
        g.fill(new Ellipse2D.Double(x - 42, groundY - 185, 84, 72));
        g.setColor(new Color(0x74D17E));
        g.fill(new Ellipse2D.Double(x - 24, groundY - 175, 48, 36));
    }

    private void drawBush(Graphics2D g, int x, int groundY) {
        g.setColor(new Color(0x3B8E47));
        g.fill(new Ellipse2D.Double(x - 28, groundY - 30, 56, 32));
        g.setColor(new Color(0x58B964));
        g.fill(new Ellipse2D.Double(x - 18, groundY - 38, 42, 34));
    }

    private void drawLabBench(Graphics2D g, int cx, int surfaceY) {
        g.setColor(new Color(0x475569));
        g.fillRect(cx - 32, surfaceY - 24, 6, 24);
        g.fillRect(cx + 26, surfaceY - 24, 6, 24);
        g.setColor(new Color(0xCBD5E1));
        g.fill(new RoundRectangle2D.Double(cx - 40, surfaceY - 28, 80, 7, 4, 4));
    }

    private void drawBrickBlock(Graphics2D g, Rectangle r) {
        g.setColor(new Color(0xB85D43));
        g.fillRect(r.x, r.y, r.width, r.height);
        g.setColor(new Color(0x7C3A27));
        g.setStroke(new BasicStroke(1.4f));
        g.drawRect(r.x, r.y, r.width, r.height);
        for (int bx = r.x + 18; bx < r.x + r.width; bx += 22) {
            g.drawLine(bx, r.y, bx, r.y + r.height);
        }
    }

    private void drawGrassPlatformBlock(Graphics2D g, Rectangle r) {
        g.setColor(new Color(0x8B5E3C));
        g.fill(new RoundRectangle2D.Double(r.x, r.y + 6, r.width, r.height - 6, 8, 8));
        g.setColor(new Color(0x56B35C));
        g.fill(new RoundRectangle2D.Double(r.x - 2, r.y, r.width + 4, 11, 8, 8));
        g.setColor(new Color(0x82DA88));
        g.fillRect(r.x + 2, r.y + 1, r.width - 4, 3);
    }

    private void drawCloud(Graphics2D g, double x, double y, double s) {
        g.setColor(new Color(255, 255, 255, 235));
        g.fill(new Ellipse2D.Double(x, y + 14 * s, 90 * s, 32 * s));
        g.fill(new Ellipse2D.Double(x + 16 * s, y, 52 * s, 40 * s));
        g.fill(new Ellipse2D.Double(x + 44 * s, y + 8 * s, 56 * s, 36 * s));
        g.fill(new Ellipse2D.Double(x + 70 * s, y + 18 * s, 60 * s, 26 * s));
    }

    private void drawHills(Graphics2D g, double baseY, double amplitude, double freq, double phase, Color color) {
        Path2D.Double hills = new Path2D.Double();
        hills.moveTo(0, GROUND_Y + 10);
        for (int x = 0; x <= WORLD_WIDTH; x += 12) {
            double y = baseY - amplitude * Math.sin(x * freq + phase) - amplitude * 0.4 * Math.sin(x * freq * 2.3 + phase);
            hills.lineTo(x, y);
        }
        hills.lineTo(WORLD_WIDTH, GROUND_Y + 10);
        hills.closePath();
        g.setColor(color);
        g.fill(hills);
    }

    // ==================================================================
    // Inner Classes: All Enemies, Bosses, Projectiles, PowerUps, FX
    // ==================================================================
    private abstract static class Enemy {
        protected double x, feetY, vx, vy;
        protected final double minPatrolX, maxPatrolX;
        protected final int width, height;
        protected int maxHp, hp;
        protected int damage, scoreValue;
        protected boolean facingRight = true;
        protected double hitFlashTimer = 0;
        protected double deathTimer = 0;
        protected double attackCooldown = 0;
        protected double attackAnimTimer = 0;
        protected double matrixFrozenTimer = 0;
        protected boolean eliminateAfterFreeze = false;

        protected Enemy(double x, double feetY, double minPatrolX, double maxPatrolX,
                        int width, int height, int maxHp, int damage, int scoreValue) {
            this.x = x;
            this.feetY = feetY;
            this.minPatrolX = minPatrolX;
            this.maxPatrolX = maxPatrolX;
            this.width = width;
            this.height = height;
            this.maxHp = maxHp;
            this.hp = maxHp;
            this.damage = damage;
            this.scoreValue = scoreValue;
        }

        public double getX() { return x; }
        public double getCenterY() { return feetY - height * 0.5; }
        public double getTopY() { return feetY - height; }
        public int getDamage() { return damage; }
        public int getScoreValue() { return scoreValue; }
        public boolean isDead() { return hp <= 0; }
        public boolean isReadyToRemove() { return isDead() && deathTimer >= 0.45; }
        public boolean canDamagePlayer() { return !isDead() && matrixFrozenTimer <= 0 && attackCooldown <= 0; }
        public boolean isBoss() { return false; }
        public String getBossTitle() { return ""; }

        public void onDealtDamage() {
            attackCooldown = 1.1;
            attackAnimTimer = 0.35;
        }

        public void freezeAndEliminate(double freezeDelay) {
            this.matrixFrozenTimer = freezeDelay;
            this.eliminateAfterFreeze = true;
            this.vx = 0;
            this.vy = 0;
        }

        public void applyFreeze(double duration) {
            this.matrixFrozenTimer = Math.max(this.matrixFrozenTimer, duration);
            this.vx = 0;
            this.vy = 0;
        }

        public Rectangle2D.Double getHitbox() {
            return new Rectangle2D.Double(x - width / 2.0, feetY - height, width, height);
        }

        public Rectangle2D.Double getAttackHitbox() {
            return new Rectangle2D.Double(x - width / 2.0 - 8, feetY - height, width + 16, height);
        }

        public void takeDamage(int amount, double sourceX) {
            if (isDead()) return;
            hp = Math.max(0, hp - amount);
            hitFlashTimer = 0.16;
            double push = (x >= sourceX) ? 1.0 : -1.0;
            vx = push * (isBoss() ? 70.0 : 140.0);
        }

        public void update(double dt, Player player, List<Rectangle> solids, int worldWidth,
                           List<EnemyProjectile> projectiles, boolean globalFreeze) {
            if (hitFlashTimer > 0) hitFlashTimer = Math.max(0, hitFlashTimer - dt);
            if (attackCooldown > 0) attackCooldown = Math.max(0, attackCooldown - dt);
            if (attackAnimTimer > 0) attackAnimTimer = Math.max(0, attackAnimTimer - dt);

            if (matrixFrozenTimer > 0) {
                matrixFrozenTimer -= dt;
                if (matrixFrozenTimer <= 0) {
                    if (eliminateAfterFreeze && !isDead()) {
                        hp = 0;
                        hitFlashTimer = 0.25;
                    }
                    eliminateAfterFreeze = false;
                }
                return;
            }

            if (isDead()) {
                deathTimer += dt;
                return;
            }

            if (globalFreeze) return;

            updateAI(dt, player, projectiles);

            if (!isFlying()) {
                vy = Math.min(vy + 2100.0 * dt, 1400.0);
            }
            x += vx * dt;
            x = Math.max(width / 2.0, Math.min(worldWidth - width / 2.0, x));

            double prevFeet = feetY;
            feetY += vy * dt;
            if (!isFlying()) {
                for (Rectangle s : solids) {
                    if (getHitbox().intersects(s.x, s.y, s.width, s.height)) {
                        if (vy >= 0 && prevFeet <= s.y + 4.0) {
                            feetY = s.y;
                            vy = 0;
                        }
                    }
                }
            }
        }

        protected boolean isFlying() { return false; }
        protected abstract void updateAI(double dt, Player player, List<EnemyProjectile> projectiles);
        public abstract void draw(Graphics2D g, double time);

        protected void drawMatrixFreezeAura(Graphics2D g) {
            if (matrixFrozenTimer <= 0) return;
            g.setColor(new Color(0, 255, 110, 85));
            g.fill(new RoundRectangle2D.Double(x - width * 0.65, feetY - height - 6, width * 1.3, height + 10, 12, 12));
            g.setColor(new Color(140, 255, 180));
            g.setStroke(new BasicStroke(1.8f));
            g.draw(new RoundRectangle2D.Double(x - width * 0.65, feetY - height - 6, width * 1.3, height + 10, 12, 12));
        }

        protected void drawHealthBar(Graphics2D g) {
            if (isDead() || maxHp <= 1 || isBoss()) return;
            double bw = 44;
            double bx = x - bw / 2.0;
            double by = feetY - height - 14;
            g.setColor(new Color(20, 24, 34, 190));
            g.fill(new RoundRectangle2D.Double(bx, by, bw, 6, 4, 4));
            g.setColor(new Color(0xEF4444));
            g.fill(new RoundRectangle2D.Double(bx, by, bw * ((double) hp / maxHp), 6, 4, 4));
        }
    }

    /** Level 1 & 7 Enemy: Mutated Fungi. */
    private static class MutatedFungi extends Enemy {
        private double patrolDir = 1.0;

        public MutatedFungi(double x, double feetY, double minX, double maxX) {
            super(x, feetY, minX, maxX, 54, 62, 105, 16, 150);
        }

        @Override
        protected void updateAI(double dt, Player player, List<EnemyProjectile> projectiles) {
            double dx = player.getX() - x;
            double dy = Math.abs(player.getFeetY() - feetY);

            if (Math.abs(dx) < 240 && dy < 85) {
                double dir = Math.signum(dx);
                facingRight = dir >= 0;
                vx += (dir * 68.0 - vx) * Math.min(1.0, 8.0 * dt);
                if (Math.abs(dx) < 58 && attackCooldown <= 0) {
                    attackAnimTimer = 0.4;
                }
            } else {
                if (x >= maxPatrolX) patrolDir = -1.0;
                if (x <= minPatrolX) patrolDir = 1.0;
                facingRight = patrolDir > 0;
                vx += (patrolDir * 44.0 - vx) * Math.min(1.0, 6.0 * dt);
            }
        }

        @Override
        public void draw(Graphics2D g2, double time) {
            Graphics2D g = (Graphics2D) g2.create();
            double squish = isDead() ? Math.max(0.15, 1.0 - deathTimer * 2.0) : (1.0 + 0.06 * Math.sin(time * 5.0 + x));
            g.translate(x, feetY);
            g.scale(1.0 + (1.0 - squish) * 0.4, squish);

            if (attackAnimTimer > 0 && !isDead()) {
                g.setColor(new Color(163, 230, 53, 95));
                g.fill(new Ellipse2D.Double(-44, -68, 88, 68));
            }

            Color stalkCol = hitFlashTimer > 0 ? Color.WHITE : new Color(0xDDD6FE);
            g.setColor(stalkCol);
            g.fill(new RoundRectangle2D.Double(-15, -38, 30, 38, 12, 12));
            g.setColor(new Color(0x3B0764));
            g.setStroke(new BasicStroke(2f));
            g.draw(new RoundRectangle2D.Double(-15, -38, 30, 38, 12, 12));

            Color capCol = hitFlashTimer > 0 ? Color.WHITE : new Color(0x7E22CE);
            g.setColor(capCol);
            g.fill(new Arc2D.Double(-30, -64, 60, 48, 0, 180, Arc2D.CHORD));
            g.setColor(new Color(0x3B0764));
            g.draw(new Arc2D.Double(-30, -64, 60, 48, 0, 180, Arc2D.CHORD));

            g.setColor(new Color(0xA3E635));
            g.fill(new Ellipse2D.Double(-18, -54, 10, 8));
            g.fill(new Ellipse2D.Double(4, -56, 12, 9));
            g.fill(new Ellipse2D.Double(-4, -46, 8, 6));

            double eyeShift = facingRight ? 4 : -4;
            g.setColor(new Color(0xFACC15));
            g.fill(new Ellipse2D.Double(-9 + eyeShift, -26, 6, 7));
            g.fill(new Ellipse2D.Double(3 + eyeShift, -26, 6, 7));

            g.dispose();
            drawMatrixFreezeAura(g2);
            drawHealthBar(g2);
        }
    }

    /** Level 1 & 7 Enemy: Mutated Lizard. */
    private static class MutatedLizard extends Enemy {
        private double patrolDir = -1.0;
        private double lungeCooldown = 0;

        public MutatedLizard(double x, double feetY, double minX, double maxX) {
            super(x, feetY, minX, maxX, 64, 42, 75, 14, 180);
        }

        @Override
        protected void updateAI(double dt, Player player, List<EnemyProjectile> projectiles) {
            if (lungeCooldown > 0) lungeCooldown = Math.max(0, lungeCooldown - dt);
            double dx = player.getX() - x;
            double dy = Math.abs(player.getFeetY() - feetY);

            if (Math.abs(dx) < 340 && dy < 110) {
                double dir = Math.signum(dx);
                facingRight = dir >= 0;
                if (Math.abs(dx) < 155 && lungeCooldown <= 0 && vy == 0) {
                    vx = dir * 320.0;
                    vy = -340.0;
                    lungeCooldown = 1.6;
                    attackAnimTimer = 0.4;
                } else {
                    vx += (dir * 155.0 - vx) * Math.min(1.0, 10.0 * dt);
                }
            } else {
                if (x >= maxPatrolX) patrolDir = -1.0;
                if (x <= minPatrolX) patrolDir = 1.0;
                facingRight = patrolDir > 0;
                vx += (patrolDir * 105.0 - vx) * Math.min(1.0, 8.0 * dt);
            }
        }

        @Override
        public void draw(Graphics2D g2, double time) {
            Graphics2D g = (Graphics2D) g2.create();
            g.translate(x, feetY);
            if (isDead()) {
                g.translate(0, -14);
                g.rotate(Math.PI);
            }
            g.scale(facingRight ? 1 : -1, 1);

            double runBob = Math.sin(time * 18.0 + x) * 2.5;
            Color bodyCol = hitFlashTimer > 0 ? Color.WHITE : new Color(0x16A34A);
            Color ridgeCol = hitFlashTimer > 0 ? Color.WHITE : new Color(0xF97316);

            Path2D.Double tail = new Path2D.Double();
            tail.moveTo(-22, -16);
            tail.quadTo(-44, -24 + runBob * 2, -52, -12 - runBob);
            tail.lineTo(-22, -10);
            tail.closePath();
            g.setColor(bodyCol);
            g.fill(tail);

            g.setStroke(new BasicStroke(4.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(new Color(0x15803D));
            g.draw(new Line2D.Double(-12, -10, -16 + runBob, 0));
            g.draw(new Line2D.Double(14, -10, 18 - runBob, 0));

            g.setColor(bodyCol);
            g.fill(new RoundRectangle2D.Double(-24, -28 + runBob, 48, 20, 14, 14));
            g.fill(new RoundRectangle2D.Double(14, -32 + runBob, 22, 16, 10, 10));

            g.setColor(ridgeCol);
            for (int sx = -16; sx <= 10; sx += 9) {
                Path2D.Double spike = new Path2D.Double();
                spike.moveTo(sx, -28 + runBob);
                spike.lineTo(sx + 4, -36 + runBob);
                spike.lineTo(sx + 8, -28 + runBob);
                spike.closePath();
                g.fill(spike);
            }

            g.setColor(new Color(0xFEF08A));
            g.fill(new Ellipse2D.Double(22, -29 + runBob, 6, 5));
            g.setColor(Color.BLACK);
            g.fillRect(25, -29 + (int) runBob, 2, 5);

            g.setColor(Color.WHITE);
            g.fillRect(26, -18 + (int) runBob, 3, 4);
            g.fillRect(31, -18 + (int) runBob, 3, 4);

            g.dispose();
            drawMatrixFreezeAura(g2);
            drawHealthBar(g2);
        }
    }

    /** Level 2 Enemy: Mini Microbus Driver (tiny height, low HP, throws cigarettes from afar). */
    private static class MiniDriver extends Enemy {
        private double patrolDir = 1.0;
        private double throwCooldown = 1.1;

        public MiniDriver(double x, double feetY, double minX, double maxX) {
            super(x, feetY, minX, maxX, 42, 60, 40, 10, 160);
        }

        @Override
        protected void updateAI(double dt, Player player, List<EnemyProjectile> projectiles) {
            if (throwCooldown > 0) throwCooldown = Math.max(0, throwCooldown - dt);
            double dx = player.getX() - x;
            double dy = Math.abs(player.getFeetY() - feetY);

            if (Math.abs(dx) < 470 && dy < 155) {
                double dir = Math.signum(dx);
                facingRight = dir >= 0;
                if (Math.abs(dx) < 160) {
                    vx += (-dir * 55.0 - vx) * Math.min(1.0, 6.0 * dt);
                } else {
                    vx += (0 - vx) * Math.min(1.0, 8.0 * dt);
                }

                if (throwCooldown <= 0) {
                    throwCooldown = 1.85;
                    attackAnimTimer = 0.35;
                    double cigSpeed = 295.0 * (facingRight ? 1.0 : -1.0);
                    projectiles.add(EnemyProjectile.cigarette(x + (facingRight ? 18 : -18), feetY - 36, cigSpeed, 12));
                }
            } else {
                if (x >= maxPatrolX) patrolDir = -1.0;
                if (x <= minPatrolX) patrolDir = 1.0;
                facingRight = patrolDir > 0;
                vx += (patrolDir * 48.0 - vx) * Math.min(1.0, 6.0 * dt);
            }
        }

        @Override
        public void draw(Graphics2D g2, double time) {
            Graphics2D g = (Graphics2D) g2.create();
            double squish = isDead() ? Math.max(0.15, 1.0 - deathTimer * 2.0) : 1.0;
            g.translate(x, feetY);
            g.scale((facingRight ? 1 : -1) * (1.0 + (1.0 - squish) * 0.35), squish);

            double bob = Math.sin(time * 9.0 + x) * 1.5;

            g.setColor(hitFlashTimer > 0 ? Color.WHITE : new Color(0x1E293B));
            g.fillRect(-9, -18, 7, 18);
            g.fillRect(3, -18, 7, 18);

            g.setColor(hitFlashTimer > 0 ? Color.WHITE : new Color(0x0284C7));
            g.fill(new RoundRectangle2D.Double(-14, -40 + bob, 28, 24, 10, 10));
            g.setColor(new Color(0xFACC15));
            g.fillRect(-12, -31 + (int) bob, 24, 4);

            g.setColor(hitFlashTimer > 0 ? Color.WHITE : new Color(0xE0A982));
            g.fill(new Ellipse2D.Double(-13, -60 + bob, 26, 22));
            g.setColor(new Color(0x27272A));
            g.setStroke(new BasicStroke(1.5f));
            g.draw(new Ellipse2D.Double(-13, -60 + bob, 26, 22));

            g.setColor(new Color(0x1E293B));
            g.fill(new Arc2D.Double(-13, -63 + bob, 26, 14, 0, 180, Arc2D.CHORD));
            g.fillRect(2, -57 + (int) bob, 14, 3);

            g.setColor(new Color(0x18181B));
            g.fill(new RoundRectangle2D.Double(-1, -46 + bob, 12, 4, 3, 3));
            g.setColor(Color.WHITE);
            g.fill(new Ellipse2D.Double(3, -53 + bob, 5, 5));
            g.setColor(Color.BLACK);
            g.fill(new Ellipse2D.Double(5, -52 + bob, 2.5, 2.5));

            double armRot = (attackAnimTimer > 0) ? -0.6 : 0.2;
            g.rotate(armRot, 4, -34 + bob);
            g.setColor(new Color(0xE0A982));
            g.fill(new RoundRectangle2D.Double(4, -36 + bob, 14, 5, 4, 4));
            g.setColor(Color.WHITE);
            g.fillRect(16, -36 + (int) bob, 8, 3);
            g.setColor(new Color(0xEF4444));
            g.fillRect(23, -36 + (int) bob, 3, 3);

            g.dispose();
            drawMatrixFreezeAura(g2);
            drawHealthBar(g2);
        }
    }

    /** Level 3 & 7 Enemy: One-hit Flying Cockroach. */
    private static class FlyingCockroach extends Enemy {
        private final double baseFlightY;
        private double patrolDir = -1.0;
        private double phaseOffset;

        public FlyingCockroach(double x, double flightY, double minX, double maxX) {
            super(x, flightY, minX, maxX, 42, 30, 1, 12, 140);
            this.baseFlightY = flightY;
            this.phaseOffset = x * 0.03;
        }

        @Override
        protected boolean isFlying() { return true; }

        @Override
        protected void updateAI(double dt, Player player, List<EnemyProjectile> projectiles) {
            double dx = player.getX() - x;
            double targetY = baseFlightY + Math.sin(phaseOffset + x * 0.025) * 26.0;

            if (Math.abs(dx) < 340) {
                double dir = Math.signum(dx);
                facingRight = dir >= 0;
                vx += (dir * 165.0 - vx) * Math.min(1.0, 6.0 * dt);
                double swoopY = (Math.abs(dx) < 190) ? (player.getCenterY() + 10) : targetY;
                vy = (swoopY - feetY) * 3.4;
            } else {
                if (x >= maxPatrolX) patrolDir = -1.0;
                if (x <= minPatrolX) patrolDir = 1.0;
                facingRight = patrolDir > 0;
                vx += (patrolDir * 115.0 - vx) * Math.min(1.0, 5.0 * dt);
                vy = (targetY - feetY) * 4.0;
            }
        }

        @Override
        public void draw(Graphics2D g2, double time) {
            Graphics2D g = (Graphics2D) g2.create();
            g.translate(x, feetY - height * 0.5);
            if (isDead()) {
                g.rotate(Math.PI);
                g.translate(0, -deathTimer * 180);
            }
            g.scale(facingRight ? 1 : -1, 1);

            double flap = Math.sin(time * 48.0 + phaseOffset);

            g.setColor(new Color(254, 243, 199, 155));
            g.fill(new Ellipse2D.Double(-18, -18 - flap * 8, 26, 10));
            g.fill(new Ellipse2D.Double(-14, -14 - flap * 5, 24, 9));

            g.setColor(hitFlashTimer > 0 ? Color.WHITE : new Color(0x7C2D12));
            g.fill(new Ellipse2D.Double(-18, -9, 34, 18));
            g.setColor(new Color(0x431407));
            g.setStroke(new BasicStroke(1.6f));
            g.draw(new Ellipse2D.Double(-18, -9, 34, 18));

            g.setColor(new Color(0x431407));
            g.fill(new Ellipse2D.Double(12, -6, 9, 12));
            g.setStroke(new BasicStroke(1.2f));
            Path2D.Double ant1 = new Path2D.Double();
            ant1.moveTo(19, -3);
            ant1.quadTo(28, -14 + flap * 3, 35, -10);
            g.draw(ant1);
            Path2D.Double ant2 = new Path2D.Double();
            ant2.moveTo(19, 2);
            ant2.quadTo(28, -6 - flap * 3, 34, -2);
            g.draw(ant2);

            for (int lx = -10; lx <= 6; lx += 8) {
                g.drawLine(lx, 7, lx - 4, 14);
            }

            g.dispose();
            drawMatrixFreezeAura(g2);
        }
    }

    /** LEVEL 4 ENEMY: Fishman Warrior serving Mr. Davy Jones. */
    private static class FishmanEnemy extends Enemy {
        private double patrolDir = -1.0;
        private double harpoonCooldown = 1.4;

        public FishmanEnemy(double x, double feetY, double minX, double maxX) {
            super(x, feetY, minX, maxX, 54, 88, 95, 16, 200);
        }

        @Override
        protected void updateAI(double dt, Player player, List<EnemyProjectile> projectiles) {
            if (harpoonCooldown > 0) harpoonCooldown = Math.max(0, harpoonCooldown - dt);
            double dx = player.getX() - x;
            double dy = Math.abs(player.getFeetY() - feetY);

            if (Math.abs(dx) < 380 && dy < 130) {
                double dir = Math.signum(dx);
                facingRight = dir >= 0;
                vx += (dir * 115.0 - vx) * Math.min(1.0, 7.0 * dt);

                if (Math.abs(dx) > 140 && harpoonCooldown <= 0) {
                    harpoonCooldown = 2.3;
                    attackAnimTimer = 0.35;
                    projectiles.add(EnemyProjectile.waterBolt(x + (facingRight ? 24 : -24), feetY - 48, 310.0 * dir, 14));
                }
            } else {
                if (x >= maxPatrolX) patrolDir = -1.0;
                if (x <= minPatrolX) patrolDir = 1.0;
                facingRight = patrolDir > 0;
                vx += (patrolDir * 68.0 - vx) * Math.min(1.0, 6.0 * dt);
            }
        }

        @Override
        public void draw(Graphics2D g2, double time) {
            Graphics2D g = (Graphics2D) g2.create();
            g.translate(x, feetY);
            if (isDead()) {
                g.translate(0, -18);
                g.rotate(Math.PI / 2.0);
            }
            g.scale(facingRight ? 1 : -1, 1);

            double swimBob = Math.sin(time * 7.0 + x) * 3.0;
            Color scaleCol = hitFlashTimer > 0 ? Color.WHITE : new Color(0x0D9488);
            Color finCol = hitFlashTimer > 0 ? Color.WHITE : new Color(0xF97316);

            // Dorsal fin & tail fin
            g.setColor(finCol);
            Path2D.Double dorsal = new Path2D.Double();
            dorsal.moveTo(-10, -76 + swimBob);
            dorsal.lineTo(-26, -64 + swimBob);
            dorsal.lineTo(-10, -48 + swimBob);
            dorsal.closePath();
            g.fill(dorsal);

            // Webbed legs
            g.setColor(scaleCol);
            g.fillRect(-11, -30, 8, 30);
            g.fillRect(4, -30, 8, 30);

            // Muscular Fishman torso
            g.fill(new RoundRectangle2D.Double(-18, -66 + swimBob, 36, 40, 14, 14));
            g.setColor(new Color(0x134E4A));
            g.draw(new RoundRectangle2D.Double(-18, -66 + swimBob, 36, 40, 14, 14));

            // Fish head & gills
            g.setColor(scaleCol);
            g.fill(new Ellipse2D.Double(-16, -88 + swimBob, 34, 26));
            g.setColor(new Color(0xFACC15));
            g.fill(new Ellipse2D.Double(6, -81 + swimBob, 8, 8));
            g.setColor(Color.BLACK);
            g.fill(new Ellipse2D.Double(9, -79 + swimBob, 4, 4));

            // Coral Trident Spear
            g.setColor(new Color(0xFDE047));
            g.setStroke(new BasicStroke(3.0f));
            g.draw(new Line2D.Double(-6, -42 + swimBob, 34, -56 + swimBob));
            g.draw(new Line2D.Double(34, -62 + swimBob, 42, -59 + swimBob));
            g.draw(new Line2D.Double(34, -56 + swimBob, 44, -56 + swimBob));
            g.draw(new Line2D.Double(34, -50 + swimBob, 42, -53 + swimBob));

            g.dispose();
            drawMatrixFreezeAura(g2);
            drawHealthBar(g2);
        }
    }

    /** LEVEL 4 BOSS: Mr. Davy Jones (Captain of the Fishmen Crew). */
    private static class DavyJonesBoss extends Enemy {
        private double patrolDir = -1.0;
        private double attackCycle = 1.6;

        public DavyJonesBoss(double x, double feetY, double minX, double maxX) {
            super(x, feetY, minX, maxX, 78, 128, 280, 22, 800);
        }

        @Override
        public boolean isBoss() { return true; }

        @Override
        public String getBossTitle() { return "BOSS: MR. DAVY JONES (CAPTAIN OF THE DEEP)"; }

        @Override
        protected void updateAI(double dt, Player player, List<EnemyProjectile> projectiles) {
            if (attackCycle > 0) attackCycle = Math.max(0, attackCycle - dt);
            double dx = player.getX() - x;

            if (Math.abs(dx) < 580) {
                double dir = Math.signum(dx);
                facingRight = dir >= 0;
                vx += (dir * 125.0 - vx) * Math.min(1.0, 6.0 * dt);

                if (attackCycle <= 0) {
                    attackCycle = 1.95;
                    attackAnimTimer = 0.45;
                    // Fires dual abyssal water-trident blasts!
                    projectiles.add(EnemyProjectile.waterBolt(x + dir * 32, feetY - 75, 345.0 * dir, 18));
                    projectiles.add(EnemyProjectile.waterBolt(x + dir * 32, feetY - 38, 315.0 * dir, 18));
                }
            } else {
                if (x >= maxPatrolX) patrolDir = -1.0;
                if (x <= minPatrolX) patrolDir = 1.0;
                facingRight = patrolDir > 0;
                vx += (patrolDir * 80.0 - vx) * Math.min(1.0, 5.0 * dt);
            }
        }

        @Override
        public void draw(Graphics2D g2, double time) {
            Graphics2D g = (Graphics2D) g2.create();
            g.translate(x, feetY);
            if (isDead()) {
                g.translate(0, -24);
                g.rotate(Math.PI / 2.0);
            }
            g.scale(facingRight ? 1 : -1, 1);

            double sway = Math.sin(time * 4.5) * 3.0;
            Color coatCol = hitFlashTimer > 0 ? Color.WHITE : new Color(0x0F766E);
            Color tentacleCol = hitFlashTimer > 0 ? Color.WHITE : new Color(0xEA580C);

            // Captain's Sea-Worn Coat & Peg Leg
            g.setColor(new Color(0x1E293B));
            g.fillRect(-16, -42, 12, 42);
            g.setColor(new Color(0x92400E));
            g.fillRect(8, -42, 7, 42); // Peg leg

            g.setColor(coatCol);
            g.fill(new RoundRectangle2D.Double(-28, -96 + sway, 56, 62, 16, 16));
            g.setColor(new Color(0xFACC15));
            g.setStroke(new BasicStroke(2.2f));
            g.draw(new RoundRectangle2D.Double(-28, -96 + sway, 56, 62, 16, 16));

            // Giant Crab Claw Left Arm
            g.setColor(new Color(0xDC2626));
            g.fill(new Ellipse2D.Double(20, -76 + sway, 32, 22));
            g.setColor(new Color(0x0F172A));
            g.drawLine(34, -65 + (int) sway, 52, -65 + (int) sway);

            // Octopus Head & Writhing Tentacle Beard!
            g.setColor(tentacleCol);
            g.fill(new Ellipse2D.Double(-22, -126 + sway, 44, 34));
            for (int t = -14; t <= 14; t += 7) {
                double wiggle = Math.sin(time * 8 + t) * 4;
                Path2D.Double tent = new Path2D.Double();
                tent.moveTo(t, -96 + sway);
                tent.quadTo(t + wiggle, -82 + sway, t - wiggle * 0.6, -70 + sway);
                g.setStroke(new BasicStroke(4.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(tent);
            }

            // Tricorne Pirate Captain Hat
            g.setColor(new Color(0x1E1B4B));
            Path2D.Double hat = new Path2D.Double();
            hat.moveTo(-34, -118 + sway);
            hat.quadTo(0, -144 + sway, 34, -118 + sway);
            hat.closePath();
            g.fill(hat);
            g.setColor(new Color(0xFACC15));
            g.draw(hat);

            // Glowing Eyes
            g.setColor(new Color(0x38BDF8));
            g.fill(new Ellipse2D.Double(4, -112 + sway, 8, 6));

            g.dispose();
            drawMatrixFreezeAura(g2);
        }
    }

    /** LEVEL 5 ENEMY: Strong 6-Armed Moon Alien. */
    private static class SixArmedAlien extends Enemy {
        private double patrolDir = -1.0;
        private double slamCooldown = 0;

        public SixArmedAlien(double x, double feetY, double minX, double maxX) {
            super(x, feetY, minX, maxX, 66, 108, 165, 22, 260);
        }

        @Override
        protected void updateAI(double dt, Player player, List<EnemyProjectile> projectiles) {
            if (slamCooldown > 0) slamCooldown = Math.max(0, slamCooldown - dt);
            double dx = player.getX() - x;
            double dy = Math.abs(player.getFeetY() - feetY);

            if (Math.abs(dx) < 380 && dy < 150) {
                double dir = Math.signum(dx);
                facingRight = dir >= 0;
                if (Math.abs(dx) < 170 && slamCooldown <= 0 && vy == 0) {
                    // Low-gravity lunar leap slam!
                    vx = dir * 280.0;
                    vy = -420.0;
                    slamCooldown = 1.8;
                    attackAnimTimer = 0.5;
                } else {
                    vx += (dir * 135.0 - vx) * Math.min(1.0, 8.0 * dt);
                }
            } else {
                if (x >= maxPatrolX) patrolDir = -1.0;
                if (x <= minPatrolX) patrolDir = 1.0;
                facingRight = patrolDir > 0;
                vx += (patrolDir * 85.0 - vx) * Math.min(1.0, 6.0 * dt);
            }
        }

        @Override
        public void draw(Graphics2D g2, double time) {
            Graphics2D g = (Graphics2D) g2.create();
            g.translate(x, feetY);
            if (isDead()) {
                g.translate(0, -20);
                g.rotate(Math.PI / 2.0);
            }
            g.scale(facingRight ? 1 : -1, 1);

            double flex = Math.sin(time * 9.0 + x) * 0.25;
            Color alienSkin = hitFlashTimer > 0 ? Color.WHITE : new Color(0x7C3AED);
            Color armorCol = hitFlashTimer > 0 ? Color.WHITE : new Color(0x312E81);

            // Heavy Alien Legs
            g.setColor(alienSkin);
            g.fillRect(-15, -36, 11, 36);
            g.fillRect(5, -36, 11, 36);

            // Broad Muscular Alien Torso
            g.fill(new RoundRectangle2D.Double(-24, -84, 48, 52, 16, 16));
            g.setColor(armorCol);
            g.fill(new RoundRectangle2D.Double(-18, -78, 36, 26, 10, 10));

            // SIX POWERFUL ARMS (3 on each side, flexing & punching!)
            g.setStroke(new BasicStroke(6.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(alienSkin);
            for (int row = 0; row < 3; row++) {
                double shoulderY = -76 + row * 14;
                double wave = Math.sin(time * 11.0 + row * 1.4 + flex) * 8;
                // Front 3 arms
                g.draw(new Line2D.Double(18, shoulderY, 38, shoulderY - 8 + wave));
                g.draw(new Line2D.Double(38, shoulderY - 8 + wave, 48, shoulderY - 18 + wave));
                // Back 3 arms
                g.draw(new Line2D.Double(-18, shoulderY, -38, shoulderY - 6 - wave));
                g.draw(new Line2D.Double(-38, shoulderY - 6 - wave, -46, shoulderY - 16 - wave));
            }

            // Alien Head with 3 Glowing Eyes & Antennae
            g.setColor(alienSkin);
            g.fill(new Ellipse2D.Double(-18, -108, 36, 28));
            g.setColor(new Color(0x4ADE80));
            g.fill(new Ellipse2D.Double(-4, -100, 7, 6));
            g.fill(new Ellipse2D.Double(7, -98, 7, 6));
            g.fill(new Ellipse2D.Double(2, -105, 6, 5));

            g.dispose();
            drawMatrixFreezeAura(g2);
            drawHealthBar(g2);
        }
    }

    /** LEVEL 6 ENEMY: Tuk-Tuk in the Riverside City throwing lit cigarettes! */
    private static class TukTukEnemy extends Enemy {
        private double patrolDir = -1.0;
        private double throwCooldown = 1.2;

        public TukTukEnemy(double x, double feetY, double minX, double maxX) {
            super(x, feetY, minX, maxX, 82, 74, 85, 16, 210);
        }

        @Override
        protected void updateAI(double dt, Player player, List<EnemyProjectile> projectiles) {
            if (throwCooldown > 0) throwCooldown = Math.max(0, throwCooldown - dt);
            double dx = player.getX() - x;
            double dy = Math.abs(player.getFeetY() - feetY);

            if (Math.abs(dx) < 500 && dy < 160) {
                double dir = Math.signum(dx);
                facingRight = dir >= 0;
                if (Math.abs(dx) > 190) {
                    vx += (dir * 135.0 - vx) * Math.min(1.0, 6.0 * dt);
                } else {
                    vx += (0 - vx) * Math.min(1.0, 8.0 * dt);
                }

                if (throwCooldown <= 0) {
                    throwCooldown = 1.65;
                    attackAnimTimer = 0.35;
                    double cigSpeed = 325.0 * (facingRight ? 1.0 : -1.0);
                    projectiles.add(EnemyProjectile.cigarette(x + (facingRight ? 34 : -34), feetY - 42, cigSpeed, 14));
                }
            } else {
                if (x >= maxPatrolX) patrolDir = -1.0;
                if (x <= minPatrolX) patrolDir = 1.0;
                facingRight = patrolDir > 0;
                vx += (patrolDir * 95.0 - vx) * Math.min(1.0, 6.0 * dt);
            }
        }

        @Override
        public void draw(Graphics2D g2, double time) {
            Graphics2D g = (Graphics2D) g2.create();
            g.translate(x, feetY);
            if (isDead()) {
                g.translate(0, -24);
                g.rotate(Math.PI);
            }
            g.scale(facingRight ? 1 : -1, 1);

            double rumble = Math.sin(time * 32.0) * 1.4;

            // Black Tuk-Tuk Canopy Roof
            g.setColor(hitFlashTimer > 0 ? Color.WHITE : new Color(0x18181B));
            g.fill(new RoundRectangle2D.Double(-38, -72 + rumble, 72, 34, 18, 18));

            // Iconic Yellow & Black Egyptian Tuk-Tuk Body
            g.setColor(hitFlashTimer > 0 ? Color.WHITE : new Color(0xFACC15));
            g.fill(new RoundRectangle2D.Double(-40, -44 + rumble, 80, 32, 12, 12));
            g.setColor(new Color(0x111827));
            g.fillRect(-38, -32 + (int) rumble, 76, 7);

            // Driver inside throwing a cigarette
            g.setColor(new Color(0xE0A982));
            g.fill(new Ellipse2D.Double(4, -56 + rumble, 16, 16));
            g.setColor(Color.WHITE);
            g.fillRect(22, -46 + (int) rumble, 8, 3);
            g.setColor(new Color(0xEF4444));
            g.fillRect(29, -46 + (int) rumble, 3, 3);

            // Headlight
            g.setColor(new Color(0xFEF08A));
            g.fill(new Ellipse2D.Double(36, -34 + rumble, 8, 10));

            // 3-Wheeler Tires
            g.setColor(new Color(0x0F172A));
            g.fill(new Ellipse2D.Double(-30, -20, 20, 20));
            g.fill(new Ellipse2D.Double(16, -20, 20, 20));
            g.setColor(new Color(0x94A3B8));
            g.fill(new Ellipse2D.Double(-24, -14, 8, 8));
            g.fill(new Ellipse2D.Double(22, -14, 8, 8));

            g.dispose();
            drawMatrixFreezeAura(g2);
            drawHealthBar(g2);
        }
    }

    /**
     * LEVEL 7 FINAL BOSS: SUPER DARIO!
     * Red-shirt plumber wearing blue work overalls ("سلبوتة الشغل"), big mustache & red cap!
     */
    private static class SuperDarioBoss extends Enemy {
        private double patrolDir = -1.0;
        private double actionTimer = 1.4;
        private int patternStep = 0;

        public SuperDarioBoss(double x, double feetY, double minX, double maxX) {
            super(x, feetY, minX, maxX, 74, 126, 360, 24, 1500);
        }

        @Override
        public boolean isBoss() { return true; }

        @Override
        public String getBossTitle() { return "FINAL BOSS: SUPER DARIO (THE RED PLUMBER)"; }

        @Override
        protected void updateAI(double dt, Player player, List<EnemyProjectile> projectiles) {
            if (actionTimer > 0) actionTimer = Math.max(0, actionTimer - dt);
            double dx = player.getX() - x;

            if (Math.abs(dx) < 640) {
                double dir = Math.signum(dx);
                facingRight = dir >= 0;

                if (actionTimer <= 0) {
                    patternStep = (patternStep + 1) % 3;
                    if (patternStep == 0 && vy == 0) {
                        // Super Plumber Jump Slam!
                        vx = dir * 310.0;
                        vy = -560.0;
                        actionTimer = 1.65;
                    } else {
                        // Throws spinning Plumber Pipe Wrenches!
                        actionTimer = 1.55;
                        attackAnimTimer = 0.4;
                        projectiles.add(EnemyProjectile.wrench(x + dir * 30, feetY - 72, 340.0 * dir, 18));
                        if (hp < maxHp / 2) {
                            // Enraged second phase below 50% HP: throws two wrenches!
                            projectiles.add(EnemyProjectile.wrench(x + dir * 30, feetY - 36, 310.0 * dir, 18));
                        }
                    }
                } else {
                    vx += (dir * 145.0 - vx) * Math.min(1.0, 6.0 * dt);
                }
            } else {
                if (x >= maxPatrolX) patrolDir = -1.0;
                if (x <= minPatrolX) patrolDir = 1.0;
                facingRight = patrolDir > 0;
                vx += (patrolDir * 90.0 - vx) * Math.min(1.0, 5.0 * dt);
            }
        }

        @Override
        public void draw(Graphics2D g2, double time) {
            Graphics2D g = (Graphics2D) g2.create();
            g.translate(x, feetY);
            if (isDead()) {
                g.translate(0, -24);
                g.rotate(Math.PI / 2.0);
            }
            g.scale(facingRight ? 1 : -1, 1);

            double runBounce = Math.abs(Math.sin(time * 10.0)) * 3.0;
            Color redShirt = hitFlashTimer > 0 ? Color.WHITE : new Color(0xDC2626);
            Color blueOveralls = hitFlashTimer > 0 ? Color.WHITE : new Color(0x1D4ED8);
            Color skin = hitFlashTimer > 0 ? Color.WHITE : new Color(0xF3CBA7);

            // Heavy Brown Work Boots
            g.setColor(new Color(0x5C3A21));
            g.fill(new RoundRectangle2D.Double(-22, -16, 20, 16, 8, 8));
            g.fill(new RoundRectangle2D.Double(4, -16, 22, 16, 8, 8));

            // Blue Work Overalls (Legs + Bib)
            g.setColor(blueOveralls);
            g.fillRect(-18, -44, 15, 30);
            g.fillRect(5, -44, 15, 30);

            // Red Plumber Shirt (Torso + Sleeves)
            g.setColor(redShirt);
            g.fill(new RoundRectangle2D.Double(-26, -90 - runBounce, 52, 48, 18, 18));

            // Blue Work Overalls Bib & Straps ("سلبوتة الشغل")
            g.setColor(blueOveralls);
            g.fill(new RoundRectangle2D.Double(-21, -74 - runBounce, 42, 36, 10, 10));
            g.fillRect(-16, -88 - (int) runBounce, 8, 18);
            g.fillRect(8, -88 - (int) runBounce, 8, 18);

            // Iconic Yellow Overalls Brass Buttons
            g.setColor(new Color(0xFACC15));
            g.fill(new Ellipse2D.Double(-15, -72 - runBounce, 6, 6));
            g.fill(new Ellipse2D.Double(9, -72 - runBounce, 6, 6));

            // White Plumber Gloves
            g.setColor(Color.WHITE);
            g.fill(new Ellipse2D.Double(20, -68 - runBounce, 16, 16));
            g.setColor(new Color(0x334155));
            g.draw(new Ellipse2D.Double(20, -68 - runBounce, 16, 16));

            // Super Dario Head, Big Nose & Thick Mustache
            g.setColor(skin);
            g.fill(new Ellipse2D.Double(-20, -118 - runBounce, 40, 32));
            // Big round nose
            g.fill(new Ellipse2D.Double(14, -106 - runBounce, 14, 11));
            // Bushy dark mustache
            g.setColor(new Color(0x27170C));
            g.fill(new RoundRectangle2D.Double(2, -97 - runBounce, 22, 7, 5, 5));

            // Eye
            g.setColor(Color.WHITE);
            g.fill(new Ellipse2D.Double(6, -112 - runBounce, 7, 9));
            g.setColor(new Color(0x1D4ED8));
            g.fill(new Ellipse2D.Double(9, -110 - runBounce, 3.5, 5));

            // Red Plumber Cap with "D" Emblem
            g.setColor(redShirt);
            g.fill(new Arc2D.Double(-22, -128 - runBounce, 44, 24, 0, 180, Arc2D.CHORD));
            g.fill(new RoundRectangle2D.Double(2, -118 - runBounce, 26, 6, 4, 4));
            g.setColor(Color.WHITE);
            g.fill(new Ellipse2D.Double(2, -125 - runBounce, 12, 10));
            g.setColor(redShirt);
            g.setFont(new Font("SansSerif", Font.BOLD, 9));
            g.drawString("D", 5, (int) (-117 - runBounce));

            g.dispose();
            drawMatrixFreezeAura(g2);
        }
    }

    /** Multi-type Enemy Projectile: Lit Cigarettes, Abyssal Water Bolts, & Plumber Wrenches. */
    private static class EnemyProjectile {
        enum Kind { CIGARETTE, WATER_BOLT, WRENCH }

        double x, y, vx;
        final int damage;
        final Kind kind;
        final String hitLabel;
        double life = 2.8;
        double frozenTimer = 0;

        private EnemyProjectile(double x, double y, double vx, int damage, Kind kind, String hitLabel) {
            this.x = x;
            this.y = y;
            this.vx = vx;
            this.damage = damage;
            this.kind = kind;
            this.hitLabel = hitLabel;
        }

        static EnemyProjectile cigarette(double x, double y, double vx, int dmg) {
            return new EnemyProjectile(x, y, vx, dmg, Kind.CIGARETTE, "CIG!");
        }

        static EnemyProjectile waterBolt(double x, double y, double vx, int dmg) {
            return new EnemyProjectile(x, y, vx, dmg, Kind.WATER_BOLT, "TRIDENT!");
        }

        static EnemyProjectile wrench(double x, double y, double vx, int dmg) {
            return new EnemyProjectile(x, y, vx, dmg, Kind.WRENCH, "WRENCH!");
        }

        void update(double dt) {
            x += vx * dt;
            life -= dt;
        }

        boolean isExpired(int worldWidth) {
            return life <= 0 || x < 0 || x > worldWidth;
        }

        Rectangle2D.Double getHitbox() {
            return new Rectangle2D.Double(x - 11, y - 6, 22, 12);
        }

        void draw(Graphics2D g2, double time) {
            Graphics2D g = (Graphics2D) g2.create();
            g.translate(x, y);

            if (kind == Kind.CIGARETTE) {
                g.rotate(Math.sin(time * 22.0 + x * 0.05) * 0.35);
                g.setColor(new Color(226, 232, 240, 120));
                g.fill(new Ellipse2D.Double(-18, -5, 10, 7));
                g.setColor(new Color(0xF59E0B));
                g.fillRect(-10, -2, 6, 4);
                g.setColor(Color.WHITE);
                g.fillRect(-4, -2, 11, 4);
                g.setColor(new Color(0xEF4444));
                g.fillRect(7, -2, 4, 4);
                g.setColor(new Color(251, 146, 60, 150));
                g.fill(new Ellipse2D.Double(5, -5, 8, 10));
            } else if (kind == Kind.WATER_BOLT) {
                g.scale(vx >= 0 ? 1 : -1, 1);
                g.setColor(new Color(56, 189, 248, 160));
                g.fill(new Ellipse2D.Double(-16, -6, 32, 12));
                g.setColor(new Color(0xE0F2FE));
                g.fill(new Ellipse2D.Double(-8, -3, 20, 6));
            } else {
                // Spinning Steel Pipe Wrench thrown by Super Dario
                g.rotate(time * 16.0);
                g.setColor(new Color(0xCBD5E1));
                g.fill(new RoundRectangle2D.Double(-12, -3, 24, 6, 3, 3));
                g.fill(new Ellipse2D.Double(-15, -7, 10, 14));
                g.fill(new Ellipse2D.Double(5, -7, 10, 14));
                g.setColor(new Color(0x334155));
                g.fillRect(-15, -3, 5, 6);
                g.fillRect(10, -3, 5, 6);
            }

            if (frozenTimer > 0) {
                g.setColor(new Color(0, 255, 110, 190));
                g.draw(new Ellipse2D.Double(-14, -8, 28, 16));
            }
            g.dispose();
        }
    }

    /** Matrix Neo Power-Up Orb (Green digital code core). */
    private static class NeoPowerUp {
        final double x, y;
        boolean collected = false;

        NeoPowerUp(double x, double y) {
            this.x = x;
            this.y = y;
        }

        Rectangle2D.Double getBounds() {
            return new Rectangle2D.Double(x - 22, y - 22, 44, 44);
        }

        void draw(Graphics2D g2, double time) {
            if (collected) return;
            Graphics2D g = (Graphics2D) g2.create();
            double bob = Math.sin(time * 4.0 + x) * 6.0;
            double cy = y + bob;

            double pulse = 0.85 + 0.15 * Math.sin(time * 7.0);
            g.setColor(new Color(0, 255, 110, (int) (75 * pulse)));
            g.fill(new Ellipse2D.Double(x - 26, cy - 26, 52, 52));

            g.setColor(new Color(0x051B11));
            g.fill(new Ellipse2D.Double(x - 16, cy - 16, 32, 32));
            g.setColor(new Color(0x00FF66));
            g.setStroke(new BasicStroke(2.2f));
            g.draw(new Ellipse2D.Double(x - 16, cy - 16, 32, 32));

            g.setFont(new Font("Monospaced", Font.BOLD, 10));
            g.setColor(new Color(0x86EFAC));
            g.drawString("NEO", (int) x - 9, (int) cy + 4);

            g.setFont(new Font("SansSerif", Font.BOLD, 10));
            g.setColor(new Color(0x4ADE80));
            g.drawString("MATRIX", (int) x - 19, (int) cy - 21);

            g.dispose();
        }
    }

    /** Black Lightning visual bolt with purple and electric-blue branching highlights. */
    private static class LightningBolt {
        private final double x1, y1, x2, y2;
        private double life, maxLife;
        private final Random r = new Random();

        public LightningBolt(double x1, double y1, double x2, double y2, double duration) {
            this.x1 = x1;
            this.y1 = y1;
            this.x2 = x2;
            this.y2 = y2;
            this.life = duration;
            this.maxLife = duration;
        }

        public void update(double dt) { life -= dt; }
        public boolean isExpired() { return life <= 0; }

        public void draw(Graphics2D g2) {
            Graphics2D g = (Graphics2D) g2.create();
            float alpha = (float) Math.max(0, Math.min(1, life / maxLife));

            Path2D.Double mainPath = buildJaggedPath(x1, y1, x2, y2, 10, 18.0);
            Path2D.Double branch1 = buildJaggedPath((x1 + x2) * 0.5, (y1 + y2) * 0.5,
                    (x1 + x2) * 0.5 + (r.nextDouble() - 0.5) * 90, (y1 + y2) * 0.5 + (r.nextDouble() - 0.5) * 90, 5, 12.0);

            g.setColor(new Color(147, 51, 234, (int) (170 * alpha)));
            g.setStroke(new BasicStroke(9.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(mainPath);
            g.setStroke(new BasicStroke(5.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(branch1);

            g.setColor(new Color(56, 189, 248, (int) (220 * alpha)));
            g.setStroke(new BasicStroke(4.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(mainPath);
            g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(branch1);

            g.setColor(new Color(10, 8, 20, (int) (245 * alpha)));
            g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(mainPath);

            g.dispose();
        }

        private Path2D.Double buildJaggedPath(double sx, double sy, double ex, double ey, int segments, double jitter) {
            Path2D.Double p = new Path2D.Double();
            p.moveTo(sx, sy);
            for (int i = 1; i < segments; i++) {
                double t = (double) i / segments;
                double px = sx + (ex - sx) * t + (r.nextDouble() - 0.5) * jitter;
                double py = sy + (ey - sy) * t + (r.nextDouble() - 0.5) * jitter;
                p.lineTo(px, py);
            }
            p.lineTo(ex, ey);
            return p;
        }
    }

    /** Interactive props: Notes, Drinks/Serums, and Terminals. */
    private static class LabInteractable {
        enum Type { TEXTBOOK, TEST_TUBES, LAB_MICROSCOPE }

        final double x, y;
        final Type type;
        final String message;
        final boolean isNote;
        final boolean heals;
        boolean used = false;

        LabInteractable(double x, double y, Type type, String message, boolean isNote, boolean heals) {
            this.x = x;
            this.y = y;
            this.type = type;
            this.message = message;
            this.isNote = isNote;
            this.heals = heals;
        }

        Rectangle2D.Double getBounds() {
            return new Rectangle2D.Double(x - 24, y - 24, 48, 48);
        }

        void draw(Graphics2D g, double time, Player player) {
            double bob = (type == Type.TEXTBOOK) ? Math.sin(time * 3.5 + x) * 6.0 : 0;
            double drawY = y + bob;

            if (!used) {
                g.setColor(new Color(56, 189, 248, 55));
                g.fill(new Ellipse2D.Double(x - 22, drawY - 22, 44, 44));
            }

            if (type == Type.TEXTBOOK) {
                g.setColor(used ? new Color(0x64748B) : new Color(0x2563EB));
                g.fill(new RoundRectangle2D.Double(x - 15, drawY - 11, 30, 22, 4, 4));
                g.setColor(new Color(0xF8FAFC));
                g.fillRect((int) x - 12, (int) drawY - 8, 24, 16);
                g.setColor(new Color(0x1D4ED8));
                g.drawLine((int) x, (int) drawY - 8, (int) x, (int) drawY + 8);
            } else if (type == Type.TEST_TUBES) {
                g.setColor(new Color(0x475569));
                g.fillRect((int) x - 16, (int) drawY + 6, 32, 5);
                Color[] liquids = {new Color(0x4ADE80), new Color(0x38BDF8), new Color(0xC084FC)};
                for (int i = 0; i < 3; i++) {
                    int tx = (int) x - 12 + i * 10;
                    g.setColor(new Color(226, 232, 240, 180));
                    g.fill(new RoundRectangle2D.Double(tx, drawY - 12, 6, 20, 4, 4));
                    if (!used) {
                        g.setColor(liquids[i]);
                        g.fillRect(tx + 1, (int) drawY - 3, 4, 10);
                    }
                }
            } else {
                g.setColor(new Color(0x334155));
                g.fillRect((int) x - 12, (int) drawY + 8, 24, 5);
                g.fillRect((int) x - 3, (int) drawY - 10, 6, 18);
                g.setColor(used ? new Color(0x64748B) : new Color(0x38F9A5));
                g.fill(new Ellipse2D.Double(x - 7, drawY - 16, 14, 9));
            }

            if (!used && Math.abs(player.getX() - x) < 75) {
                g.setFont(new Font("SansSerif", Font.BOLD, 11));
                g.setColor(Color.WHITE);
                g.drawString("[E]", (int) x - 8, (int) drawY - 22);
            }
        }
    }

    private static class Particle {
        double x, y, vx, vy, life, maxLife, size;
        Color color;

        Particle(double x, double y, double vx, double vy, double life, double size, Color color) {
            this.x = x; this.y = y; this.vx = vx; this.vy = vy;
            this.life = life; this.maxLife = life; this.size = size; this.color = color;
        }

        void update(double dt) {
            x += vx * dt;
            y += vy * dt;
            vy += 260 * dt;
            life -= dt;
        }

        void draw(Graphics2D g) {
            int alpha = (int) Math.max(0, Math.min(255, 255 * (life / maxLife)));
            g.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), alpha));
            g.fill(new Ellipse2D.Double(x - size / 2, y - size / 2, size, size));
        }
    }

    private static class FloatingText {
        final String text;
        double x, y, life = 0.85;
        final Color color;

        FloatingText(String text, double x, double y, Color color) {
            this.text = text; this.x = x; this.y = y; this.color = color;
        }

        void update(double dt) {
            y -= 34 * dt;
            life -= dt;
        }

        void draw(Graphics2D g) {
            int alpha = (int) Math.max(0, Math.min(255, 255 * (life / 0.85)));
            g.setFont(new Font("SansSerif", Font.BOLD, 13));
            g.setColor(new Color(0, 0, 0, alpha));
            g.drawString(text, (int) x - 18, (int) y + 1);
            g.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), alpha));
            g.drawString(text, (int) x - 19, (int) y);
        }
    }
}
