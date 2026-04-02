package com.rhythmkey.test.djmax;

import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.*;
import java.util.logging.*;
import javax.swing.*;

import com.github.kwhat.jnativehook.GlobalScreen;
import com.github.kwhat.jnativehook.NativeHookException;
import com.github.kwhat.jnativehook.keyboard.NativeKeyEvent;
import com.github.kwhat.jnativehook.keyboard.NativeKeyListener;

public class App1 extends JFrame implements NativeKeyListener {

    private final ConcurrentHashMap<String, KeyPanel> keyMap = new ConcurrentHashMap<>();
    private final Map<Integer, KeyPanel> laneMap = new HashMap<>(); 
    private KeyPanel targetPanel = null;
    private boolean isSettingMode = false;
    private PlayFieldWindow playField;
    private Point initialClick;
    private final String CONFIG_FILE = "keys.properties";

    // --- 실시간 KPS 계산용 변수 ---
    private final ConcurrentLinkedQueue<Long> inputTimestamps = new ConcurrentLinkedQueue<>();
    private double currentKpsValue = 0.0;
    private JLabel kpsLabel;

    private final Color COLOR_SKYBLUE = new Color(135, 206, 235);
    private final Color COLOR_BLUE = new Color(50, 150, 255);    
    private final Color COLOR_CYAN = new Color(0, 255, 255);      
    private final Color COLOR_RED = new Color(255, 50, 50);       

    public App1() {
        setTitle("DJMAX Visualizer - Number Only KPS");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setAlwaysOnTop(true);
        getContentPane().setBackground(Color.BLACK);
        setLayout(new BoxLayout(getContentPane(), BoxLayout.Y_AXIS));

        addMouseListener(new MouseAdapter() { public void mousePressed(MouseEvent e) { initialClick = e.getPoint(); } });
        addMouseMotionListener(new MouseAdapter() {
            public void mouseDragged(MouseEvent e) {
                setLocation(getLocation().x + e.getX() - initialClick.x, getLocation().y + e.getY() - initialClick.y);
            }
        });

        Logger.getLogger(GlobalScreen.class.getPackage().getName()).setLevel(Level.OFF);

        JPanel controlBar = new JPanel(new BorderLayout(15, 0));
        controlBar.setBackground(new Color(30, 30, 30));
        
        JButton setBtn = new JButton("키 설정 모드: OFF");
        setBtn.setFocusable(false);
        setBtn.addActionListener(e -> {
            isSettingMode = !isSettingMode;
            setBtn.setText(isSettingMode ? "설정 중..." : "키 설정 모드: OFF");
            if (!isSettingMode) targetPanel = null;
            repaint();
        });
        
        kpsLabel = new JLabel("0.0");
        kpsLabel.setForeground(Color.YELLOW);
        kpsLabel.setFont(new Font("Monospaced", Font.BOLD, 18));
        kpsLabel.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 15));

        controlBar.add(setBtn, BorderLayout.WEST);
        controlBar.add(kpsLabel, BorderLayout.EAST);
        add(controlBar);

        setupKeyLayout();
        loadKeySettings();
        playField = new PlayFieldWindow();

        try {
            GlobalScreen.registerNativeHook();
            GlobalScreen.addNativeKeyListener(this);
        } catch (NativeHookException ex) { ex.printStackTrace(); }

        new javax.swing.Timer(16, e -> calculateRealtimeKPS()).start();

        pack(); setLocation(50, 100); setVisible(true);
    }

    private void setupKeyLayout() {
        JPanel mainRow = new JPanel(new FlowLayout(FlowLayout.CENTER, 5, 10));
        mainRow.setBackground(Color.BLACK);
        mainRow.add(createKey("A", Color.WHITE, 55, 120, 0));
        mainRow.add(createKey("S", COLOR_SKYBLUE, 55, 120, 1));
        mainRow.add(createKey("D", Color.WHITE, 55, 120, 2));
        mainRow.add(Box.createRigidArea(new Dimension(20, 0)));
        mainRow.add(createKey("L", Color.WHITE, 55, 120, 3));
        mainRow.add(createKey(";", COLOR_BLUE, 55, 120, 4));
        mainRow.add(createKey("'", Color.WHITE, 55, 120, 5));
        add(mainRow);

        JPanel bottomGrid = new JPanel(new GridLayout(2, 2, 10, 5));
        bottomGrid.setBackground(Color.BLACK);
        bottomGrid.setBorder(BorderFactory.createEmptyBorder(0, 10, 10, 10));
        bottomGrid.add(createKey("SHIFT", COLOR_RED, 180, 45, 6)); 
        bottomGrid.add(createKey("0xE36", COLOR_RED, 180, 45, 7)); 
        bottomGrid.add(createKey("SPACE", COLOR_CYAN, 180, 45, 8)); 
        bottomGrid.add(createKey("KANA", COLOR_CYAN, 180, 45, 9));
        add(bottomGrid);
    }

    private void calculateRealtimeKPS() {
        long now = System.currentTimeMillis();
        while (!inputTimestamps.isEmpty() && now - inputTimestamps.peek() > 1000) {
            inputTimestamps.poll();
        }

        int count = inputTimestamps.size();
        if (count < 2) {
            currentKpsValue *= 0.85; 
            if (currentKpsValue < 0.05) currentKpsValue = 0.0;
        } else {
            Long first = inputTimestamps.peek();
            long duration = now - first;
            if (duration > 0) {
                double rawKps = (count / (duration / 1000.0));
                currentKpsValue = currentKpsValue * 0.6 + rawKps * 0.4;
            }
        }

        String kpsStr = String.format("%.1f", currentKpsValue);
        kpsLabel.setText(kpsStr);
        if (playField != null) playField.setKpsText(kpsStr);
    }

    private KeyPanel createKey(String label, Color color, int w, int h, int lane) {
        KeyPanel p = new KeyPanel(label, color, w, h, lane);
        laneMap.put(lane, p);
        return p;
    }

    @Override public void nativeKeyPressed(NativeKeyEvent e) {
        inputTimestamps.add(System.currentTimeMillis());
        String id = e.getKeyCode() + "_" + e.getKeyLocation();
        if (isSettingMode && targetPanel != null) {
            keyMap.entrySet().removeIf(entry -> entry.getValue() == targetPanel);
            keyMap.put(id, targetPanel);
            targetPanel.setLabel(NativeKeyEvent.getKeyText(e.getKeyCode()));
            saveKeySettings();
            targetPanel = null; repaint(); return;
        }
        KeyPanel p = keyMap.get(id);
        if (p != null && !p.isPressed) { 
            p.setPressed(true); 
            if (playField != null) playField.startNote(p.laneIndex); 
        }
    }

    @Override public void nativeKeyReleased(NativeKeyEvent e) {
        KeyPanel p = keyMap.get(e.getKeyCode() + "_" + e.getKeyLocation());
        if (p != null) { 
            p.setPressed(false); 
            if (playField != null) playField.stopNote(p.laneIndex); 
        }
    }

    @Override public void nativeKeyTyped(NativeKeyEvent e) {}

    private void saveKeySettings() {
        Properties props = new Properties();
        keyMap.forEach((id, panel) -> props.setProperty(String.valueOf(panel.laneIndex), id));
        try (OutputStream out = new FileOutputStream(CONFIG_FILE)) {
            props.store(out, "DJMAX Key Config");
        } catch (IOException e) { e.printStackTrace(); }
    }

    private void loadKeySettings() {
        File file = new File(CONFIG_FILE);
        if (!file.exists()) {
            bindInitialKey(NativeKeyEvent.VC_A, 1, laneMap.get(0));
            bindInitialKey(NativeKeyEvent.VC_S, 1, laneMap.get(1));
            bindInitialKey(NativeKeyEvent.VC_D, 1, laneMap.get(2));
            bindInitialKey(NativeKeyEvent.VC_L, 1, laneMap.get(3));
            bindInitialKey(NativeKeyEvent.VC_SEMICOLON, 1, laneMap.get(4));
            bindInitialKey(NativeKeyEvent.VC_QUOTE, 1, laneMap.get(5));
            return;
        }
        Properties props = new Properties();
        try (InputStream in = new FileInputStream(CONFIG_FILE)) {
            props.load(in);
            props.forEach((laneIdx, id) -> {
                int idx = Integer.parseInt((String)laneIdx);
                KeyPanel p = laneMap.get(idx);
                if (p != null) {
                    keyMap.put((String)id, p);
                    try {
                        int code = Integer.parseInt(((String)id).split("_")[0]);
                        p.setLabel(NativeKeyEvent.getKeyText(code));
                    } catch (Exception e) {}
                }
            });
        } catch (IOException e) { e.printStackTrace(); }
    }

    private void bindInitialKey(int code, int loc, KeyPanel panel) {
        if(panel != null) keyMap.put(code + "_" + loc, panel);
    }

    class KeyPanel extends JPanel {
        String label; Color hitColor; boolean isPressed = false; int laneIndex;
        public KeyPanel(String label, Color color, int w, int h, int lane) {
            this.label = label; this.hitColor = color; this.laneIndex = lane;
            setPreferredSize(new Dimension(w, h)); setBackground(new Color(45, 45, 45));
            setBorder(BorderFactory.createLineBorder(Color.DARK_GRAY));
            addMouseListener(new MouseAdapter() { 
                public void mouseClicked(MouseEvent e) { if(isSettingMode) { targetPanel = KeyPanel.this; repaint(); } } 
            });
        }
        public void setLabel(String l) { this.label = l.toUpperCase(); }
        public void setPressed(boolean p) { this.isPressed = p; setBackground(p ? hitColor : new Color(45, 45, 45)); }
        @Override protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            if (targetPanel == this) { g.setColor(Color.YELLOW); g.drawRect(0,0,getWidth()-1,getHeight()-1); }
            g.setColor(isPressed ? Color.BLACK : Color.LIGHT_GRAY);
            g.setFont(new Font("SansSerif", Font.BOLD, 10));
            FontMetrics fm = g.getFontMetrics();
            g.drawString(label, (getWidth()-fm.stringWidth(label))/2, getHeight()/2 + 5);
        }
    }

    class PlayFieldWindow extends JFrame {
        private final List<Note> notes = new CopyOnWriteArrayList<>();
        private final Note[] activeNotes = new Note[11];
        private final int LANE_WIDTH = 42; private final int START_X = 30;
        private final int CENTER_GAP = 22; private final int NOTE_HEIGHT = 20;
        private float travelTimeSec = 0.48f; 
        private Point viewerClick;
        private String kpsText = "0.0";

        public void setKpsText(String text) { this.kpsText = text; }

        public PlayFieldWindow() {
            setUndecorated(true); setBackground(new Color(0, 0, 0, 1)); setAlwaysOnTop(true);
            setSize(450, 850); setLocation(800, 50);
            
            JPanel p = new JPanel() {
                @Override protected void paintComponent(Graphics g) {
                    super.paintComponent(g);
                    Graphics2D g2 = (Graphics2D) g;
                    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    for(Note n : notes) {
                        if (n.height > 0) drawNote(g2, n.lane, (int)n.y - (int)n.height, (int)n.height, 40);
                        drawNote(g2, n.lane, (int)n.y, NOTE_HEIGHT, 200);
                    }
                    drawKPS(g2);
                }

                private void drawKPS(Graphics2D g2) {
                    g2.setFont(new Font("Exo 2", Font.ITALIC | Font.BOLD, 36)); // 숫자가 더 잘 보이도록 크기 키움
                    FontMetrics fm = g2.getFontMetrics();
                    int x = getWidth() - fm.stringWidth(kpsText) - 25;
                    int y = getHeight() - 40;
                    g2.setColor(new Color(0, 0, 0, 150));
                    g2.drawString(kpsText, x + 2, y + 2);
                    g2.setColor(Color.WHITE);
                    g2.drawString(kpsText, x, y);
                }

                private void drawNote(Graphics2D g2, int lane, int y, int h, int alpha) {
                    Color c;
                    if (lane == 1) c = COLOR_SKYBLUE;
                    else if (lane == 4) c = COLOR_BLUE;
                    else if (lane <= 5) c = (lane == 0 || lane == 2 || lane == 3 || lane == 5) ? Color.WHITE : new Color(180, 180, 180);
                    else if (lane == 6 || lane == 7) c = COLOR_RED;
                    else c = COLOR_CYAN;
                    g2.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), alpha));
                    if (lane <= 2) g2.fillRect(START_X + lane * LANE_WIDTH + 2, y, LANE_WIDTH - 4, h);
                    else if (lane <= 5) g2.fillRect(START_X + (lane * LANE_WIDTH) + CENTER_GAP, y, LANE_WIDTH - 4, h);
                    else if (lane == 6 || lane == 8) g2.fillRect(START_X + 2, y, LANE_WIDTH * 3 - 4, h);
                    else g2.fillRect(START_X + (LANE_WIDTH * 3) + CENTER_GAP, y, LANE_WIDTH * 3 - 4, h);
                }
            };
            
            p.addMouseListener(new MouseAdapter() { public void mousePressed(MouseEvent e) { viewerClick = e.getPoint(); } });
            p.addMouseMotionListener(new MouseAdapter() {
                public void mouseDragged(MouseEvent e) { setLocation(getLocation().x + e.getX() - viewerClick.x, getLocation().y + e.getY() - viewerClick.y); }
            });
            p.setOpaque(false); add(p); setVisible(true);

            new Thread(() -> {
                long lastTime = System.currentTimeMillis();
                while(true) {
                    long currentTime = System.currentTimeMillis();
                    float step = (getHeight() / (travelTimeSec * 1000f)) * (currentTime - lastTime);
                    lastTime = currentTime;
                    for(Note n : notes) {
                        n.y += step; if (n.isHolding) n.height += step;
                        if(n.y - n.height > getHeight() + 100) notes.remove(n);
                    }
                    p.repaint();
                    try { Thread.sleep(7); } catch(Exception ignored){}
                }
            }).start();
        }

        public void startNote(int lane) { if(lane >= 0) { Note n = new Note(lane, 0); notes.add(n); activeNotes[lane] = n; } }
        public void stopNote(int lane) { if(lane >= 0 && activeNotes[lane] != null) { activeNotes[lane].isHolding = false; activeNotes[lane] = null; } }
        class Note { int lane; float y; float height = 0; boolean isHolding = true; Note(int l, float y) { this.lane = l; this.y = y; } }
    }

    public static void main(String[] args) { SwingUtilities.invokeLater(App1::new); }
}