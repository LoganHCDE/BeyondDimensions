package com.wintercogs.beyonddimensions.util;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.util.FileUtil;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Write NBT files so that a crash leaves either the old or the new file, never a part of one
 */
public final class SafeNbtFile
{
    private SafeNbtFile()
    {
    }

    public static void write(CompoundTag tag, Path file) throws IOException
    {
        FileUtil.createDirectoriesSafe(file.getParent());
        Path written = file.resolveSibling(file.getFileName() + ".tmp");
        // Minecraft writes through to the disk here, so the new file is complete before it takes the place of the old one.
        NbtIo.writeCompressed(tag, written);
        try
        {
            Files.move(written, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        }
        catch (AtomicMoveNotSupportedException exception)
        {
            Files.move(written, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
