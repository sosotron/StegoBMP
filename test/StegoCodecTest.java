import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;

/** Проверки запускаются с включённым -ea. */
public final class StegoCodecTest {
    public static void main(String[] args) throws Exception {
        if (!StegoCodecTest.class.desiredAssertionStatus()) throw new AssertionError("Запустите тест с ключом -ea");
        BufferedImage image = new BufferedImage(64, 64, BufferedImage.TYPE_INT_RGB);
        java.util.Random random = new java.util.Random(51);
        for (int y=0;y<64;y++) for (int x=0;x<64;x++) image.setRGB(x,y,random.nextInt(0x1000000));
        String text = "Проверка НЗБ: Java, Ёж и 🚀\nВторая строка";
        BufferedImage result = StegoCodec.embed(image,text);
        assert text.equals(StegoCodec.extract(result));
        BufferedImage visualized = StegoCodec.visualizeBits(result);
        for (int y=0;y<64;y++) for (int x=0;x<64;x++) {
            int before=image.getRGB(x,y), after=result.getRGB(x,y);
            assert ((before ^ after) & 0xFEFEFE) == 0 : "Изменились старшие биты";
            int vis=visualized.getRGB(x,y);
            for (int shift : new int[]{16,8,0}) assert ((vis>>shift)&255)==(((after>>shift)&1)*255);
        }
        assert "".equals(StegoCodec.extract(StegoCodec.embed(image,"")));
        String max = new String(new char[(int) StegoCodec.capacityBytes(image)]).replace('\0','A');
        assert max.equals(StegoCodec.extract(StegoCodec.embed(image,max)));
        expectFailure(() -> StegoCodec.embed(image,max+"A"));
        expectFailure(() -> StegoCodec.extract(new BufferedImage(40,40,BufferedImage.TYPE_INT_RGB)));
        expectFailure(() -> StegoCodec.embed(new BufferedImage(1,1,BufferedImage.TYPE_INT_RGB),""));
        Path path=Files.createTempFile("stego-check-", ".bmp");
        try { assert ImageIO.write(result,"bmp",path.toFile()); assert text.equals(StegoCodec.extract(ImageIO.read(path.toFile()))); }
        finally { Files.deleteIfExists(path); }
        System.out.println("Все проверки НЗБ пройдены.");
    }
    private interface Checked { void run() throws Exception; }
    private static void expectFailure(Checked action) throws Exception {
        try { action.run(); throw new AssertionError("Ожидалась ошибка"); } catch (IOException expected) { }
    }
}
