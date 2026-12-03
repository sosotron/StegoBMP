import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.awt.Image;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.filechooser.FileNameExtensionFilter;

/** Окно для вложения текста и просмотра младших битов BMP. */
public final class StegoWindow extends JFrame {
    private final JTextField sourcePath = new JTextField();
    private final JTextField resultPath = new JTextField();
    private final JTextArea message = new JTextArea(4, 50);
    private final JLabel status = new JLabel("Выберите исходное изображение BMP.");
    private final JLabel[] previews = { new JLabel("Нет изображения", 0), new JLabel("Нет изображения", 0),
        new JLabel("Нет изображения", 0), new JLabel("Нет изображения", 0) };
    private BufferedImage original, encoded;

    public StegoWindow() {
        super("Стеганография BMP — метод НЗБ");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1100, 800); setMinimumSize(new Dimension(760, 600)); setLocationRelativeTo(null);
        JPanel paths = new JPanel(new GridLayout(2, 1, 4, 4));
        paths.add(pathRow("Оригинал BMP:", sourcePath, false));
        paths.add(pathRow("Изображение с текстом:", resultPath, true));
        JPanel images = new JPanel(new GridLayout(2, 2, 6, 6));
        String[] titles = {"Оригинал", "Изображение с вложением", "Младшие биты оригинала", "Младшие биты изображения с вложением"};
        for (int i = 0; i < previews.length; i++) {
            JPanel panel = new JPanel(new BorderLayout()); panel.setBorder(BorderFactory.createTitledBorder(titles[i]));
            panel.add(previews[i], BorderLayout.CENTER); images.add(panel);
        }
        message.setLineWrap(true); message.setWrapStyleWord(true);
        JPanel controls = new JPanel(new BorderLayout(4, 4));
        JScrollPane scroll = new JScrollPane(message); scroll.setBorder(BorderFactory.createTitledBorder("Текст для вложения / извлечённый текст"));
        controls.add(scroll, BorderLayout.CENTER);
        JPanel buttons = new JPanel();
        JButton load = new JButton("Открыть оригинал"); load.addActionListener(e -> runAction(this::loadOriginal));
        JButton embed = new JButton("Вложить и сохранить BMP"); embed.addActionListener(e -> runAction(this::embed));
        JButton extract = new JButton("Открыть результат и извлечь"); extract.addActionListener(e -> runAction(this::extract));
        buttons.add(load); buttons.add(embed); buttons.add(extract);
        JPanel south = new JPanel(new BorderLayout()); south.add(buttons, BorderLayout.NORTH); south.add(status, BorderLayout.SOUTH);
        controls.add(south, BorderLayout.SOUTH);
        add(paths, BorderLayout.NORTH); add(images, BorderLayout.CENTER); add(controls, BorderLayout.SOUTH);
        addComponentListener(new java.awt.event.ComponentAdapter() { public void componentResized(java.awt.event.ComponentEvent e) { refreshPreviews(); } });
    }
    private JPanel pathRow(String name, JTextField field, boolean save) {
        JPanel row = new JPanel(new BorderLayout(5, 0)); row.add(new JLabel(name), BorderLayout.WEST); row.add(field, BorderLayout.CENTER);
        JButton browse = new JButton("Обзор..."); browse.addActionListener(e -> {
            JFileChooser chooser = new JFileChooser(); chooser.setFileFilter(new FileNameExtensionFilter("Изображения BMP (*.bmp)", "bmp"));
            int choice = save ? chooser.showSaveDialog(this) : chooser.showOpenDialog(this);
            if (choice == JFileChooser.APPROVE_OPTION) field.setText(chooser.getSelectedFile().getAbsolutePath());
        }); row.add(browse, BorderLayout.EAST); return row;
    }
    private interface CheckedAction { void run() throws Exception; }
    private void runAction(CheckedAction action) {
        try { action.run(); } catch (Exception e) { status.setText("Ошибка: " + e.getMessage()); JOptionPane.showMessageDialog(this, e.getMessage(), "Ошибка", JOptionPane.ERROR_MESSAGE); }
    }
    private static Path path(JTextField field) throws IOException {
        String value = field.getText().trim(); if (value.isEmpty()) throw new IOException("Укажите путь к файлу.");
        return Paths.get(value).toAbsolutePath().normalize();
    }
    private static BufferedImage readBmp(Path path) throws IOException {
        try (java.io.InputStream in = Files.newInputStream(path)) {
            if (in.read() != 'B' || in.read() != 'M') throw new IOException("Файл не является BMP.");
        }
        BufferedImage image = ImageIO.read(path.toFile());
        if (image == null) throw new IOException("Не удалось прочитать изображение BMP.");
        return image;
    }
    private void loadOriginal() throws IOException {
        original = readBmp(path(sourcePath)); encoded = null; refreshPreviews();
        status.setText("Оригинал открыт. Максимальный размер текста: " + StegoCodec.capacityBytes(original) + " байт UTF-8.");
    }
    private void embed() throws IOException {
        Path source = path(sourcePath), result = path(resultPath);
        if (!result.toString().toLowerCase(java.util.Locale.ROOT).endsWith(".bmp")) throw new IOException("Выходной файл должен иметь расширение .bmp.");
        if (source.equals(result) || (Files.exists(result) && Files.isSameFile(source, result))) throw new IOException("Исходный и выходной файлы должны отличаться.");
        if (Files.exists(result)) throw new IOException("Выходной файл уже существует. Выберите другое имя.");
        BufferedImage input = readBmp(source);
        BufferedImage output = StegoCodec.embed(input, message.getText());
        Path parent = result.getParent(); if (parent == null || !Files.isDirectory(parent)) throw new IOException("Папка назначения не существует.");
        Path tmp = Files.createTempFile(parent, "stego-", ".bmp");
        try { if (!ImageIO.write(output, "bmp", tmp.toFile())) throw new IOException("Запись BMP недоступна.");
            Files.move(tmp, result); }
        finally { Files.deleteIfExists(tmp); }
        original = input; encoded = readBmp(result); refreshPreviews();
        status.setText("Сообщение вложено и сохранено: " + result);
        JOptionPane.showMessageDialog(this, "Файл сохранён. Размер текста: " + message.getText().getBytes(java.nio.charset.StandardCharsets.UTF_8).length + " байт.");
    }
    private void extract() throws IOException {
        BufferedImage image = readBmp(path(resultPath)); String decoded = StegoCodec.extract(image);
        encoded = image; message.setText(decoded); refreshPreviews(); status.setText("Сообщение извлечено из BMP.");
    }
    private void refreshPreviews() {
        BufferedImage[] images = {original, encoded, original == null ? null : StegoCodec.visualizeBits(original), encoded == null ? null : StegoCodec.visualizeBits(encoded)};
        for (int i = 0; i < previews.length; i++) {
            JLabel label = previews[i]; BufferedImage img = images[i];
            if (img == null) { label.setIcon(null); label.setText("Нет изображения"); continue; }
            int w = Math.max(1, label.getWidth() - 12), h = Math.max(1, label.getHeight() - 12);
            double scale = Math.min((double) w / img.getWidth(), (double) h / img.getHeight());
            Image scaled = img.getScaledInstance(Math.max(1, (int) (img.getWidth() * scale)), Math.max(1, (int) (img.getHeight() * scale)), Image.SCALE_FAST);
            label.setText(null); label.setIcon(new ImageIcon(scaled));
        }
    }
    public static void main(String[] args) { SwingUtilities.invokeLater(() -> new StegoWindow().setVisible(true)); }
}
