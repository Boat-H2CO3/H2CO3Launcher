package org.koishi.launcher.h2co3core.util;

import java.io.DataInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * 从 zip/jar 包内读取 ELF 头并解析目标架构的工具方法。
 */
public final class ElfUtils {

    private ElfUtils() {
    }

    public static String getElfArchFromZip(File zipFile, String elfEntryPath) {
        String arch = "";
        try (ZipFile zip = new ZipFile(zipFile)) {
            ZipEntry entry = zip.getEntry(elfEntryPath);
            if (entry == null || entry.isDirectory()) {
                return arch;
            }
            try (InputStream stream = zip.getInputStream(entry);
                 DataInputStream dataStream = new DataInputStream(stream)) {
                byte[] magic = new byte[4];
                dataStream.readFully(magic);
                if (!(magic[0] == 0x7F && magic[1] == 'E' && magic[2] == 'L' && magic[3] == 'F')) {
                    return arch;
                }
                byte[] eIdentRest = new byte[12];
                dataStream.readFully(eIdentRest);
                int eiData = eIdentRest[1] & 0xFF;
                dataStream.skipBytes(2);
                byte[] machineBytes = new byte[2];
                dataStream.readFully(machineBytes);
                ByteOrder byteOrder = (eiData == 1) ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN;
                int machineType = ByteBuffer.wrap(machineBytes).order(byteOrder).getShort() & 0xFFFF;
                switch (machineType) {
                    case 0x03: arch = "x86"; break;
                    case 0x3E: arch = "x86_64"; break;
                    case 0x28: arch = "ARM"; break;
                    case 0xB7: arch = "AArch64"; break;
                    case 0x08: arch = "MIPS"; break;
                    case 0xF3: arch = "RISC-V"; break;
                    case 0x2A: arch = "SPARC"; break;
                    case 0x18: arch = "ARM64"; break;
                    default: arch = ""; break;
                }
            }
        } catch (IOException e) {

        }
        return arch;
    }
}
