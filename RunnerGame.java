import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.io.File;
import java.io.IOException;
import java.util.*;

// 🧬 Inheritance: RunnerGame สืบทอด (extends) JFrame
//ตัวหน้าต่างหลักของเกม
public class RunnerGame extends JFrame {

    // 🧱 Constructor
    public RunnerGame() {
        setTitle("Power Pawplona");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setResizable(false);

        // 🧩 Composition: RunnerGame มี GamePanel
        GamePanel gp = new GamePanel();
        add(gp);
        pack();
        setLocationRelativeTo(null);
        setVisible(true);
        gp.startThread();
    }

    public static void main(String[] args) {
        // ใช้ Runnable → Polymorphism ผ่าน interface Runnable
        SwingUtilities.invokeLater(RunnerGame::new);
    }
}

// 🧬 Inheritance: GamePanel สืบทอด JPanel
//ตัวเกมหลัก
class GamePanel extends JPanel implements Runnable, KeyListener {
    //ตัวแปรหลัก
    static final int W = 900, H = 480;
    Thread gameThread;
    volatile boolean running = false;

    enum GameState { MENU, PLAYING, PAUSED, GAMEOVER }
    GameState state = GameState.MENU;

    Rectangle player;
    double vy = 0;
    boolean onGround = true;
    int playerSpeed = 4;
    int slowedTimer = 0;
    int score = 0;
    int highScore = 0;
    double distance = 0;
    int power = 0;
    boolean powerActive = false;
    int powerTimer = 0;

    ArrayList<Sprite> boxes = new ArrayList<>();
    ArrayList<Sprite> bones = new ArrayList<>();
    ArrayList<Sprite> bulls = new ArrayList<>();

    int bgX = 0;

    boolean left=false, right=false, up=false, space=false;
    Random rnd = new Random();
    long lastSpawn = 0, lastBullSpawn = 0;
    int boxInterval = 1200, bullInterval = 4000;
    double gameSpeed = 4;

    BufferedImage imgDog, imgBull, imgBone, imgBox, imgBG;

    Sound bgm = new Sound();
    Sound sfx = new Sound();

    // 🧱 Constructor
    // ตัวสร้าง GamePanel
    public GamePanel() {
        setPreferredSize(new Dimension(W,H));
        setFocusable(true);
        addKeyListener(this);
        player = new Rectangle(120, H - 40 - 64, 64, 64);
        loadImages();

        // 🟢 เพิ่ม MouseListener สำหรับปุ่ม Exit ตอน Game Over
        addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (state == GameState.GAMEOVER) {
                    int mx = e.getX(), my = e.getY();
                    // ตรวจสอบตำแหน่งคลิกอยู่ในปุ่ม Exit หรือไม่
                    if (mx >= W/2 - 60 && mx <= W/2 + 60 && my >= H/2 + 100 && my <= H/2 + 140) {
                        System.exit(0); // 🔴 ออกจากเกม
                    }
                }
            }
        });
    }

    // โหลดภาพ
    void loadImages() {
        try {
            imgDog = ImageIO.read(new File("dog.png"));
            imgBull = ImageIO.read(new File("bull.png"));
            imgBone = ImageIO.read(new File("bone.png"));
            imgBox = ImageIO.read(new File("box.png"));
            imgBG = ImageIO.read(new File("bg.png"));
            imgBG = resizeImage(imgBG, W, H);
        } catch (IOException e) {
            System.err.println("⚠️ ไม่พบไฟล์ภาพ ตรวจสอบชื่อไฟล์อีกครั้ง");
        }
    }

    BufferedImage resizeImage(BufferedImage original, int width, int height) {
        Image tmp = original.getScaledInstance(width, height, Image.SCALE_SMOOTH);
        BufferedImage resized = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2d = resized.createGraphics();
        g2d.drawImage(tmp, 0, 0, null);
        g2d.dispose();
        return resized;
    }

    // เริ่มเธรดเกม
    public void startThread() {
        running = true;
        gameThread = new Thread(this);
        gameThread.start();
    }

    // เริ่มเกม
    void startGame() {
        boxes.clear(); bones.clear(); bulls.clear();
        player.setLocation(120, H - 40 - player.height);
        vy=0; onGround=true;
        score=0; distance=0;
        power=0; powerActive=false; powerTimer=0;
        slowedTimer = 0; gameSpeed = 4;
        lastSpawn = System.currentTimeMillis();
        lastBullSpawn = System.currentTimeMillis();
        state = GameState.PLAYING;

        bgm.stop();
        bgm.playSound("bgm.wav", true);
        sfx.playSound("start.wav", false);
    }

    // เกมจบ
    void gameOver() {
        state = GameState.GAMEOVER;
        bgm.stop();
        sfx.playSound("over.wav", false);
        if (score > highScore) highScore = score;
    }


    
    @Override
    // ลูปเกมหลัก
    public void run() {
        long prev = System.currentTimeMillis();
        while(running){
            long now = System.currentTimeMillis();
            int dt = (int)Math.min(40, now - prev);
            prev = now;
            if(state == GameState.PLAYING) update(dt);
            repaint();
            try { Thread.sleep(16); } catch(Exception e){}
        }
    }

    // อัปเดตสถานะเกม
    void update(int dt) {
        if(slowedTimer > 0) slowedTimer -= dt;
        int currentSpeed = slowedTimer > 0 ? 2 : playerSpeed;

        // เคลื่อนที่ซ้ายขวา
        if(left) player.x -= currentSpeed;
        if(right) player.x += currentSpeed;
        player.x = Math.max(0, Math.min(W - player.width, player.x));

        // กระโดด
        if(up && onGround){
            vy = -15;
            onGround = false;
            sfx.playSound("jump.wav", false);
        }

        // แรงโน้มถ่วง
        vy += 0.7;
        player.y += (int)vy;

        // ตรวจสอบพื้น
        int groundY = H - 40;
        if(player.y + player.height >= groundY){
            player.y = groundY - player.height;
            vy = 0;
            onGround = true;
        }

        // Spawn obstacles & bones
        if(System.currentTimeMillis()-lastSpawn > boxInterval){
            lastSpawn = System.currentTimeMillis();
            boxInterval = Math.max(1000, (int)(1500 - distance / 8));
            if(rnd.nextInt(100) < 30){
                boxes.add(new Sprite(W+40, groundY-70, 64,64, - (gameSpeed + rnd.nextDouble()*2), imgBox));
            } else {
                bones.add(new Sprite(W+40, groundY-160-rnd.nextInt(100), 32,32, - (gameSpeed + rnd.nextDouble()), imgBone));
            }
        }

        // Spawn bulls
        if(System.currentTimeMillis()-lastBullSpawn > bullInterval){
            lastBullSpawn = System.currentTimeMillis();
            bullInterval = Math.max(3000, (int)(4000 - distance/5));
            bulls.add(new Sprite(W+60, groundY-55, 72,48, - (gameSpeed + 2 + rnd.nextDouble()*1.5), imgBull));
        }

        // Background
        bgX -= (int)gameSpeed;
        if (bgX <= -W) bgX = 0;

        // Boxes
        for(int i=boxes.size()-1;i>=0;i--){
            Sprite o = boxes.get(i);
            o.x += o.vx;
            if(o.x + o.w < -50) boxes.remove(i);
            else if(o.getRect().intersects(player)){
                boxes.remove(i);
                if(!powerActive) {
                    slowedTimer = 1000;
                    vy = -6;
                    score = Math.max(0, score - 5);
                    sfx.playSound("hit.wav", false);
                }
            }
        }

        // Bones
        for(int i=bones.size()-1;i>=0;i--){
            Sprite b = bones.get(i);
            b.x += b.vx;
            if(b.x + b.w < -50) bones.remove(i);
            else if(b.getRect().intersects(player)){
                bones.remove(i);
                score += 10;
                power = Math.min(100, power + 25);
                sfx.playSound("bone.wav", false);
            }
        }

        // Bulls
        for(int i=bulls.size()-1;i>=0;i--){
            Sprite bull = bulls.get(i);
            bull.x += bull.vx;
            if(bull.x + bull.w < -50) bulls.remove(i);
            else if(bull.getRect().intersects(player)){
                if(powerActive){
                    bulls.remove(i);
                    score += 20;
                }else{
                    sfx.playSound("hit.wav", false);
                    gameOver();
                }
            }
        }

        // Power mode
        if(space && power>=100 && !powerActive){
            powerActive = true;
            powerTimer = 2000;
            power = 0;
            sfx.playSound("power.wav", false);
        }
        if(powerActive){
            powerTimer -= dt;
            if(powerTimer<=0){ powerActive=false; powerTimer=0; }
        }

        distance += 0.25 * dt;
        if(distance % 1000 < 5) gameSpeed += 0.2;
        score += (int)(dt * 0.05);
    }

    @Override
    protected void paintComponent(Graphics g0){
        super.paintComponent(g0);
        Graphics2D g = (Graphics2D)g0;
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);

        if (imgBG != null) {
            g.drawImage(imgBG, bgX, 0, null);
            g.drawImage(imgBG, bgX + W, 0, null);
        }

        if (state == GameState.PLAYING || state == GameState.PAUSED || state == GameState.GAMEOVER) {
            for(Sprite b: bones) g.drawImage(imgBone,(int)b.x,(int)b.y,b.w,b.h,null);
            for(Sprite o: boxes) g.drawImage(imgBox,(int)o.x,(int)o.y,o.w,o.h,null);
            for(Sprite bull: bulls) g.drawImage(imgBull,(int)bull.x,(int)bull.y,bull.w,bull.h,null);
            if(powerActive){
                g.setColor(new Color(255,255,150,180));
                g.fillRoundRect(player.x-10,player.y-10,player.width+20,player.height+20,20,20);
            }
            g.drawImage(imgDog,player.x,player.y,player.width,player.height,null);
        }

        g.setColor(Color.BLACK);
        g.drawString("Score: "+score,15,20);
        g.drawString("High Score: "+highScore,15,40);
        g.drawString("Power: "+power+(powerActive?" (ACTIVE)":"")+"%",15,60);

        g.setFont(new Font("Arial", Font.BOLD, 36));
        if(state == GameState.MENU){
            g.setColor(new Color(0,0,0,180));
            g.fillRect(0,0,W,H);
            g.setColor(Color.WHITE);
            g.drawString("      Power Pawplona ", W/2 - 200, H/2 - 40);
            g.setFont(new Font("Arial", Font.PLAIN, 20));
            g.drawString("Press ENTER to Start", W/2 - 90, H/2 + 20);
        } 
        else if(state == GameState.PAUSED){
            g.setColor(new Color(0,0,0,150));
            g.fillRect(0,0,W,H);
            g.setColor(Color.YELLOW);
            g.drawString("PAUSED", W/2 - 80, H/2);
        } 
        else if(state == GameState.GAMEOVER){
            g.setColor(new Color(255,0,0,180));
            g.fillRect(0,0,W,H);
            g.setColor(Color.WHITE);
            g.drawString("      GAME OVER ", W/2 - 160, H/2 - 30);
            g.setFont(new Font("Arial", Font.PLAIN, 20));
            g.drawString("Press ENTER to Restart", W/2 - 100, H/2 + 20);
            g.drawString("High Score: "+highScore,W/2 - 90, H/2 + 60);

            // 🟢 วาดปุ่ม Exit
            g.setColor(new Color(50,50,50,200));
            g.fillRoundRect(W/2 - 60, H/2 + 100, 120, 40, 15, 15);
            g.setColor(Color.WHITE);
            g.drawString("Exit", W/2 - 20, H/2 + 128);
        }
    }

    @Override public void keyTyped(KeyEvent e){}
    @Override public void keyPressed(KeyEvent e){
        switch(e.getKeyCode()){
            case KeyEvent.VK_LEFT -> left=true;
            case KeyEvent.VK_RIGHT -> right=true;
            case KeyEvent.VK_UP -> up=true;
            case KeyEvent.VK_SPACE -> space=true;
            case KeyEvent.VK_ENTER -> {
                if(state == GameState.MENU || state == GameState.GAMEOVER)
                    startGame();
            }
            case KeyEvent.VK_P -> {
                if(state == GameState.PLAYING){
                    state = GameState.PAUSED;
                    bgm.stop();
                    sfx.playSound("pause.wav", false);
                }
                else if(state == GameState.PAUSED){
                    state = GameState.PLAYING;
                    bgm.playSound("bgm.wav", true);
                }
            }
        }
    }
    @Override public void keyReleased(KeyEvent e){
        switch(e.getKeyCode()){
            case KeyEvent.VK_LEFT -> left=false;
            case KeyEvent.VK_RIGHT -> right=false;
            case KeyEvent.VK_UP -> up=false;
            case KeyEvent.VK_SPACE -> space=false;
        }
    }
}

// 🧩 Sprite Class
class Sprite {
    double x,y,vx;
    int w,h;
    Image img;
    Sprite(double x,double y,int w,int h,double vx,Image img){
        this.x=x;this.y=y;this.w=w;this.h=h;this.vx=vx;this.img=img;
    }
    Rectangle getRect(){ return new Rectangle((int)x,(int)y,w,h); }
}
