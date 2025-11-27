import javafx.animation.AnimationTimer;
import javafx.application.Application;
import javafx.geometry.Point2D;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Button;
import javafx.scene.image.Image;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import java.util.ArrayList;

public class TowerPlacementGame extends Application {

    enum TowerType { MAGMA, ESCARCHA }

    private TowerType selectedTowerType = null;
    private ArrayList<Tower> towers = new ArrayList<>();
    private ArrayList<Enemy> enemies = new ArrayList<>();
    private ArrayList<Bullet> bullets = new ArrayList<>();
    private ArrayList<Central> centrals = new ArrayList<>();
    private AnimationTimer gameLoop;

    private double playerX = 400, playerY = 300;
    int wave = 1, enemiesToSpawn = 0, playerHP = 20, playerMoney = 100;
    long lastSpawn = 0;

    int fireTowerCost = 50;
    int iceTowerCost = 40;

    int enemiesDefeated = 0;
    int highScore = 0;

    private Image iceKnight, fireKnight, playerBaseImg, fireCentralImg, iceCentralImg, backgroundMap;

    class Tower {
        double x, y;
        TowerType type;
        int level = 1, damage = 10, range = 120, upgradeCost = 30;
        long lastShot = 0, cooldown = 600_000_000;
        Image skin;

        Tower(double x, double y, TowerType t) {
            this.x = x; this.y = y; this.type = t;
            if (t == TowerType.MAGMA) {
                skin = new Image(getClass().getResource("/assets/ally_magma.png").toExternalForm());
                damage = 12;
            } else {
                skin = new Image(getClass().getResource("/assets/ally_ice.png").toExternalForm());
                damage = 8;
            }
        }

        boolean canShoot(long now) { return now - lastShot >= cooldown; }

        void shoot(long now, Enemy e) {
            lastShot = now;
            bullets.add(new Bullet(x, y, e, damage, type));
        }

        void upgrade() {
            if (playerMoney >= upgradeCost) {
                playerMoney -= upgradeCost;
                level++;
                damage += 5;
                range += 20;
                upgradeCost += 20;
            }
        }

        void draw(GraphicsContext g) {
            g.drawImage(skin, x - 25, y - 25, 50, 50);
            g.setFill(Color.BLACK);
            g.fillText("Lv" + level, x - 10, y - 35);
        }
    }

    class Enemy {
        double x, y;
        double baseSpeed = 0.6;
        double speed = baseSpeed;
        long slowEnd = 0;
        int hp = 30;
        Image skin;

        Enemy(double x, double y, Image skin) {
            this.x = x; this.y = y; this.skin = skin;
        }

        void applySlow(double factor, long durationNanos, long now) {
            speed = baseSpeed * factor;
            slowEnd = now + durationNanos;
        }

        void tick(long now) {
            if (now > slowEnd) speed = baseSpeed;
        }

        void move() {
            Point2D d = new Point2D(playerX, playerY).subtract(x, y).normalize();
            x += d.getX() * speed;
            y += d.getY() * speed;
        }

        boolean reachedBase() { return new Point2D(x, y).distance(playerX, playerY) < 20; }

        void draw(GraphicsContext g) { g.drawImage(skin, x - 20, y - 20, 40, 40); }
    }

    class TitanCeniza extends Enemy {
        TitanCeniza(double x, double y, Image skin) {
            super(x, y, skin);
            hp = 200;
            baseSpeed = 0.5;
            speed = baseSpeed;
        }
    }

    class FenixNucleo extends Enemy {
        boolean revived = false;
        FenixNucleo(double x, double y, Image skin) {
            super(x, y, skin);
            hp = 100;
            baseSpeed = 1.0;
            speed = baseSpeed;
        }
        @Override
        void tick(long now) {
            super.tick(now);
            if (hp <= 0 && !revived) {
                hp = 50;
                revived = true;
            }
        }
    }

    class GolemEscarcha extends Enemy {
        GolemEscarcha(double x, double y, Image skin) {
            super(x, y, skin);
            hp = 300;
            baseSpeed = 0.3;
            speed = baseSpeed;
        }
    }

    class Bullet {
        double x, y;
        Enemy target;
        int dmg;
        double speed = 1.5;
        TowerType sourceType;

        Bullet(double x, double y, Enemy t, int d, TowerType src) {
            this.x = x; this.y = y; this.target = t; this.dmg = d; this.sourceType = src;
        }

        boolean update(long now) {
            if (target == null || target.hp <= 0) return true;
            Point2D d = new Point2D(target.x - x, target.y - y).normalize();
            x += d.getX() * speed; y += d.getY() * speed;
            if (new Point2D(x, y).distance(target.x, target.y) < 10) {
                target.hp -= dmg;
                if (sourceType == TowerType.ESCARCHA) {
                    target.applySlow(0.7, 2_000_000_000L, now);
                }
                return true;
            }
            return false;
        }

        void draw(GraphicsContext g) {
            g.setFill(Color.BLACK);
            g.fillOval(x - 3, y - 3, 6, 6);
        }
    }

    class Central {
        double x, y;
        Image skin;
        Central(double x, double y, Image skin) { this.x = x; this.y = y; this.skin = skin; }
        void draw(GraphicsContext g) { g.drawImage(skin, x - 30, y - 30, 60, 60); }
    }

    @Override public void start(Stage st){
        iceKnight = new Image(getClass().getResource("/assets/ice_knight.png").toExternalForm());
        fireKnight = new Image(getClass().getResource("/assets/fire_knight.png").toExternalForm());
        playerBaseImg = new Image(getClass().getResource("/assets/player_base.png").toExternalForm());
        fireCentralImg = new Image(getClass().getResource("/assets/fire_central.png").toExternalForm());
        iceCentralImg = new Image(getClass().getResource("/assets/ice_central.png").toExternalForm());
        backgroundMap = new Image(getClass().getResource("/assets/background_map.png").toExternalForm());

        BorderPane root = new BorderPane();
        Canvas cv = new Canvas(800, 600);
        GraphicsContext g = cv.getGraphicsContext2D();

        Button magma = new Button("Magma ($" + fireTowerCost + ")");
        Button frost = new Button("Escarcha ($" + iceTowerCost + ")");
        Button up = new Button("Mejorar última");
        Button globalDamage = new Button("Mejora global: +10% daño ($100)");
        Button globalSpeed = new Button("Mejora global: +20% velocidad ($150)");
        Button globalLife = new Button("Mejora global: +1 vida ($200)");

        magma.setOnAction(e -> selectedTowerType = TowerType.MAGMA);
        frost.setOnAction(e -> selectedTowerType = TowerType.ESCARCHA);
        up.setOnAction(e -> { if (!towers.isEmpty()) towers.get(towers.size()-1).upgrade(); });

        globalDamage.setOnAction(e -> { if (playerMoney >= 100) { playerMoney -= 100; for (Tower t : towers) t.damage = (int)(t.damage * 1.1); } });
        globalSpeed.setOnAction(e -> { if (playerMoney >= 150) { playerMoney -= 150; for (Tower t : towers) t.cooldown = (long)(t.cooldown * 0.8); } });
        globalLife.setOnAction(e -> { if (playerMoney >= 200) { playerMoney -= 200; playerHP += 1; } });

        root.setTop(new HBox(10, magma, frost, up, globalDamage, globalSpeed, globalLife));
        root.setCenter(cv);

        cv.addEventHandler(MouseEvent.MOUSE_CLICKED, e -> {
            if (selectedTowerType != null) {
                double x = e.getX();
                double y = e.getY();
                if (!isValidPlacement(x, y) || isOnPath(x, y)) {
                    System.out.println("No puedes colocar torre aquí");
                    return;
                }
                if (selectedTowerType == TowerType.MAGMA && playerMoney >= fireTowerCost) {
                    towers.add(new Tower(x, y, TowerType.MAGMA));
                    playerMoney -= fireTowerCost;
                    fireTowerCost += 5;
                    magma.setText("Magma ($" + fireTowerCost + ")");
                } else if (selectedTowerType == TowerType.ESCARCHA && playerMoney >= iceTowerCost) {
                    towers.add(new Tower(x, y, TowerType.ESCARCHA));
                    playerMoney -= iceTowerCost;
                    iceTowerCost += 4;
                    frost.setText("Escarcha ($" + iceTowerCost + ")");
                }
            }
        });

        centrals.add(new Central(50, 300, fireCentralImg));
        centrals.add(new Central(750, 300, iceCentralImg));

        startWave();

        gameLoop = new AnimationTimer() {
            public void handle(long now) {
                g.drawImage(backgroundMap, 0, 0, 800, 600);
                g.drawImage(playerBaseImg, playerX - 30, playerY - 30, 60, 60);

                for (Tower t : towers) {
                    for (Enemy en : enemies) {
                        if (new Point2D(t.x, t.y).distance(en.x, en.y) < t.range && t.canShoot(now)) {
                            t.shoot(now, en);
                            break;
                        }
                    }
                    t.draw(g);
                }

                for (Central c : centrals) c.draw(g);

                if (enemiesToSpawn > 0 && now - lastSpawn > 1_800_000_000L) {
                    Central spawn = (Math.random() < 0.5) ? centrals.get(0) : centrals.get(1);
                    Image skin = (spawn == centrals.get(0)) ? fireKnight : iceKnight;
                    Enemy en = new Enemy(spawn.x, spawn.y, skin);
                    en.hp += wave * 5;
                    enemies.add(en);
                    enemiesToSpawn--;
                    lastSpawn = now;
                }

                enemies.removeIf(e -> {
                    e.tick(now);
                    e.move();
                    if (e.reachedBase()) { playerHP--; return true; }
                    return e.hp <= 0;
                });

                bullets.removeIf(b -> {
                    boolean hit = b.update(now);
                    if (hit) {
                        playerMoney += 2;
                        enemiesDefeated += 1;
                    }
                    return hit;
                });

                enemies.forEach(e -> e.draw(g));
                bullets.forEach(b -> b.draw(g));

                g.setFill(Color.BLACK);
                g.fillText("HP: " + playerHP, 20, 20);
                g.fillText("Oleada: " + wave, 20, 40);
                g.fillText("Dinero: $" + playerMoney, 20, 60);
                g.fillText("Derrotados: " + enemiesDefeated, 20, 80);
                g.fillText("Mejor récord: " + highScore, 20, 100);

                if (playerHP <= 0) {
                    gameLoop.stop();
                    if (enemiesDefeated > highScore) highScore = enemiesDefeated;
                    g.setFill(Color.RED);
                    g.fillText("GAME OVER", 350, 300);
                    g.fillText("Tu puntuación: " + enemiesDefeated, 350, 320);
                    g.fillText("Mejor récord: " + highScore, 350, 340);
                    Button restartBtn = new Button("Reiniciar partida");
                    restartBtn.setOnAction(ev -> resetGame(magma, frost, root));
                    root.setBottom(new HBox(restartBtn));
                }

                if (enemies.isEmpty() && enemiesToSpawn == 0) startWave();
            }
        };
        gameLoop.start();

        st.setScene(new Scene(root, 800, 600));
        st.setTitle("Tower Defense con Base Central");
        st.show();
    }

    void startWave() {
        enemiesToSpawn = wave * 5;
        Central spawn = (Math.random() < 0.5) ? centrals.get(0) : centrals.get(1);
        if (wave % 15 == 0) {
            Image golemImg = new Image(getClass().getResource("/assets/golem_escarcha.png").toExternalForm());
            enemies.add(new GolemEscarcha(spawn.x, spawn.y, golemImg));
        } else if (wave % 3 == 0) {
            Image fenixImg = new Image(getClass().getResource("/assets/fenix_nucleo.png").toExternalForm());
            enemies.add(new FenixNucleo(spawn.x, spawn.y, fenixImg));
        } else if (wave % 5 == 0) {
            Image titanImg = new Image(getClass().getResource("/assets/titan_ceniza.png").toExternalForm());
            enemies.add(new TitanCeniza(spawn.x, spawn.y, titanImg));
        }
        wave++;
    }

    void resetGame(Button magma, Button frost, BorderPane root) {
        towers.clear();
        enemies.clear();
        bullets.clear();
        playerHP = 20;
        playerMoney = 100;
        wave = 1;
        enemiesDefeated = 0;
        fireTowerCost = 50;
        iceTowerCost = 40;
        magma.setText("Magma ($" + fireTowerCost + ")");
        frost.setText("Escarcha ($" + iceTowerCost + ")");
        root.setBottom(null);
        startWave();
        gameLoop.start();
    }

    boolean isValidPlacement(double x, double y) {
        return y > 350 && y < 580 && x > 20 && x < 780;
    }

    boolean isOnPath(double x, double y) {
        return y > 250 && y < 350;
    }

    public static void main(String[] args) {
        launch(args);
    }
}
