import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/** Встраивание в младшие биты компонент R, G, B; сигнатура и длина — 8 байт. */
public final class StegoCodec {
    private static final byte[] MAGIC = { 'L', 'S', 'B', '1' };
    private static final int HEADER_BYTES = 8;
    private StegoCodec() { }

    public static long capacityBytes(BufferedImage image) {
        return Math.max(0L, ((long) image.getWidth() * image.getHeight() * 3 / 8) - HEADER_BYTES);
    }

    public static BufferedImage embed(BufferedImage input, String text) throws IOException {
        byte[] data = text.getBytes(StandardCharsets.UTF_8);
        if (data.length > capacityBytes(input)) throw new IOException("Текст слишком длинный для этого изображения.");
        if ((long) input.getWidth() * input.getHeight() * 3 < HEADER_BYTES * 8L)
            throw new IOException("Изображение слишком маленькое для заголовка.");
        ByteArrayOutputStream payload = new ByteArrayOutputStream();
        payload.write(MAGIC); payload.write(ByteBuffer.allocate(4).putInt(data.length).array()); payload.write(data);
        byte[] bytes = payload.toByteArray();
        BufferedImage result = new BufferedImage(input.getWidth(), input.getHeight(), BufferedImage.TYPE_INT_RGB);
        long bitIndex = 0;
        for (int y = 0; y < input.getHeight(); y++) {
            for (int x = 0; x < input.getWidth(); x++) {
                int rgb = input.getRGB(x, y) & 0xFFFFFF;
                for (int shift : new int[]{16, 8, 0}) {
                    if (bitIndex < (long) bytes.length * 8) {
                        int bit = (bytes[(int) (bitIndex / 8)] >>> (7 - (int) (bitIndex % 8))) & 1;
                        rgb = (rgb & ~(1 << shift)) | (bit << shift);
                        bitIndex++;
                    }
                }
                result.setRGB(x, y, rgb);
            }
        }
        return result;
    }

    public static String extract(BufferedImage image) throws IOException {
        long availableBits = (long) image.getWidth() * image.getHeight() * 3;
        if (availableBits < HEADER_BYTES * 8L) throw new IOException("Изображение слишком маленькое.");
        byte[] header = readBytes(image, HEADER_BYTES);
        if (!Arrays.equals(MAGIC, Arrays.copyOf(header, 4))) throw new IOException("Встроенное сообщение не найдено.");
        int length = ByteBuffer.wrap(header, 4, 4).getInt();
        if (length < 0 || (long) length > capacityBytes(image)) throw new IOException("Некорректная длина сообщения.");
        byte[] all = readBytes(image, HEADER_BYTES + length);
        try {
            return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(all, HEADER_BYTES, length)).toString();
        } catch (CharacterCodingException e) { throw new IOException("Повреждён текст UTF-8.", e); }
    }

    private static byte[] readBytes(BufferedImage image, int count) {
        byte[] result = new byte[count]; long bitIndex = 0;
        outer: for (int y = 0; y < image.getHeight(); y++) for (int x = 0; x < image.getWidth(); x++) {
            int rgb = image.getRGB(x, y);
            for (int shift : new int[]{16, 8, 0}) {
                if (bitIndex >= (long) count * 8) break outer;
                result[(int) (bitIndex / 8)] |= (byte) (((rgb >> shift) & 1) << (7 - (int) (bitIndex % 8)));
                bitIndex++;
            }
        }
        return result;
    }

    /** Каждый младший бит превращается в 0 или 255 в соответствующем канале. */
    public static BufferedImage visualizeBits(BufferedImage image) {
        BufferedImage result = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < image.getHeight(); y++) for (int x = 0; x < image.getWidth(); x++) {
            int rgb = image.getRGB(x, y);
            int r = ((rgb >> 16) & 1) * 255, g = ((rgb >> 8) & 1) * 255, b = (rgb & 1) * 255;
            result.setRGB(x, y, (r << 16) | (g << 8) | b);
        }
        return result;
    }
}
