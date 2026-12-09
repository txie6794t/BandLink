package tw.bandlink.xiaomi;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import tw.bandlink.proto.xiaomi.XiaomiProto;

public class WearAppTest {
    private static byte[] zip(final String name, final String content) throws Exception {
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(out)) {
            z.putNextEntry(new ZipEntry(name));
            z.write(content.getBytes(StandardCharsets.UTF_8));
            z.closeEntry();
        }
        return out.toByteArray();
    }

    @Test
    public void readsManifest() throws Exception {
        final RpkFile f = RpkFile.parse(zip("manifest.json",
                "{\"package\":\"tw.bandlink.timer\",\"name\":\"計時器\",\"versionName\":\"1.0.0\",\"versionCode\":3}"));
        assertTrue(f.valid);
        assertEquals("tw.bandlink.timer", f.id);
        assertEquals("計時器", f.name);
        assertEquals(3, f.versionCode);
    }

    @Test
    public void rejectsOtherFiles() throws Exception {
        assertFalse(RpkFile.parse(zip("other.txt", "x")).valid);
        assertFalse(RpkFile.parse(new byte[]{0x5A, (byte) 0xA5, 1, 2}).valid);
    }

    @Test
    public void bundledAppsParse() throws Exception {
        final File dir = new File("src/main/assets/bandapps");
        final File[] rpks = dir.listFiles((d, n) -> n.endsWith(".rpk"));
        if (rpks == null) {
            return;
        }
        for (final File f : rpks) {
            final RpkFile r = RpkFile.parse(Files.readAllBytes(f.toPath()));
            assertTrue(f.getName(), r.valid);
            assertEquals(f.getName(), r.id + ".rpk");
        }
    }

    @Test
    public void phoneAppStatusEchoesAppAndFingerprint() throws Exception {
        final com.google.protobuf.ByteString fp = com.google.protobuf.ByteString.copyFrom(new byte[]{0x38, 0x3e, 0x40});
        final XiaomiProto.Command c = WearAppCommands.phoneAppStatus("tw.bandlink.phone", fp, WearAppCommands.PHONE_APP_CONNECTED);
        assertEquals(20, c.getType());
        assertEquals(7, c.getSubtype());
        // rpk field 8 = {1: {1: package, 2: fingerprint}, 2: status}
        final byte[] rpk = c.getRpk().toByteArray();
        assertEquals(0x42, rpk[0] & 0xff);
        assertEquals("tw.bandlink.phone", c.getRpk().getRpkSessionEnd().getApp().getId());
        assertEquals(fp, c.getRpk().getRpkSessionEnd().getApp().getSha());
        assertEquals(1, c.getRpk().getRpkSessionEnd().getUnknown2());
    }

    @Test
    public void bandStatusRequestParses() throws Exception {
        // 20/6 body captured from the band: rpk field 5 = {1: "tw.bandlink.phone", 2: 20-byte fingerprint}
        final byte[] body = Hex.parse("2a290a1174772e62616e646c696e6b2e70686f6e651214383e40c4a180876d76b830b9e358bda92322c487");
        final tw.bandlink.proto.xiaomi.Rpk rpk = tw.bandlink.proto.xiaomi.Rpk.parseFrom(body);
        assertEquals("tw.bandlink.phone", rpk.getRpkDel().getId());
        assertEquals(20, rpk.getRpkDel().getSha().size());
    }

    @Test
    public void installCommandCarriesIdVersionAndSize() {
        final XiaomiProto.Command c = WearAppCommands.install("tw.bandlink.todo", 2, 12345);
        assertEquals(20, c.getType());
        assertEquals(1, c.getSubtype());
        assertEquals("tw.bandlink.todo", c.getRpk().getRpkInfo().getId());
        assertEquals(2, c.getRpk().getRpkInfo().getUnknown2());
        assertEquals(12345, c.getRpk().getRpkInfo().getSize());
    }
}
