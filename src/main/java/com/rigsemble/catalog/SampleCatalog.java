package com.rigsemble.catalog;

import java.util.List;
import java.util.Set;

/** The sample parts and sample prices shown in the app. */
public final class SampleCatalog {

    private SampleCatalog() {
    }

    public static Catalog create() {
        return new Catalog(List.of(
            new Cpu("cpu-7800x3d", "AMD Ryzen 7 7800X3D", "Ryzen 7 7800X3D", "8C/16T · AM5 · 120W", 112_000, Socket.AM5, 120, 92),
            new Cpu("cpu-7600", "AMD Ryzen 5 7600", "Ryzen 5 7600", "6C/12T · AM5 · 65W", 58_500, Socket.AM5, 65, 68),
            new Cpu("cpu-14700k", "Intel Core i7-14700K", "Core i7-14700K", "20C/28T · LGA1700 · 253W", 118_000, Socket.LGA1700, 253, 90),
            new AirCooler("cool-ak400", "DeepCool AK400", "AK400", "155 mm air · 220W", 9_500, 220, Set.of(Socket.AM5, Socket.LGA1700), 155),
            new AirCooler("cool-ak620", "DeepCool AK620", "AK620", "160 mm air · 260W", 15_500, 260, Set.of(Socket.AM5, Socket.LGA1700), 160),
            new LiquidCooler("cool-le520", "DeepCool LE520", "LE520", "240 mm liquid · 220W", 21_000, 220, Set.of(Socket.AM5, Socket.LGA1700), 240),
            new LiquidCooler("cool-le720", "DeepCool LE720", "LE720", "360 mm liquid · 250W", 29_500, 250, Set.of(Socket.AM5, Socket.LGA1700), 360),
            new AirCooler("cool-basic", "Basic cooler (example)", "Basic cooler", "60 mm air · 65W", 3_500, 65, Set.of(Socket.AM5), 60),

            new Gpu("gpu-rtx-4070s", "GeForce RTX 4070 Super", "RTX 4070 Super 12GB", "12GB GDDR6X · 220W", 189_000, 220, 72, 244, 300, 40, 2),
            new Gpu("gpu-rx-7800xt", "Radeon RX 7800 XT", "RX 7800 XT 16GB", "16GB GDDR6 · 263W", 162_000, 263, 69, 267, 322, 46, 2),
            new Gpu("gpu-rtx-4090", "GeForce RTX 4090", "RTX 4090 24GB", "24GB GDDR6X · 450W", 585_000, 450, 100, 304, 372, 60, 3),

            new Motherboard("mb-b650", "MSI MAG B650 Tomahawk", "B650 Tomahawk", "AM5 · ATX · 4× DDR5", 72_000, Socket.AM5, MemoryType.DDR5),
            new Motherboard("mb-z790", "ASUS Prime Z790-P", "Prime Z790-P", "LGA1700 · ATX · 4× DDR5", 68_000, Socket.LGA1700, MemoryType.DDR5),
            new Motherboard("mb-z790-d4", "ASUS Prime Z790-P D4", "Prime Z790-P D4", "LGA1700 · ATX · 4× DDR4", 64_000, Socket.LGA1700, MemoryType.DDR4),

            new Memory("ram-32", "32GB DDR5-6000 CL30", "32GB DDR5-6000 CL30", "2×16GB · 2 slots free", 34_500, MemoryType.DDR5, 32, 72),
            new Memory("ram-64", "64GB DDR5-6000 CL30", "64GB DDR5-6000 CL30", "2×32GB · 2 slots free", 66_000, MemoryType.DDR5, 64, 96),
            new Memory("ram-32-d4", "32GB DDR4-3600 CL18", "32GB DDR4-3600 CL18", "2×16GB · 2 slots free", 24_000, MemoryType.DDR4, 32, 60),

            new Storage("ssd-990pro", "Samsung 990 Pro 2TB", "Samsung 990 Pro 2TB", "NVMe Gen4 · 7,450 MB/s", 41_000),
            new Storage("ssd-sn770", "WD Black SN770 1TB", "WD Black SN770 1TB", "NVMe Gen4 · 5,150 MB/s", 21_500),

            new PowerSupply("psu-750", "Corsair RM750e", "Corsair RM750e", "750W · 80+ Gold", 29_000, 750, 150),
            new PowerSupply("psu-1000", "Corsair RM1000x", "Corsair RM1000x", "1000W · 80+ Gold", 46_000, 1000, 190),

            new Case("case-o11", "Lian Li O11 Vision", "Lian Li O11 Vision", "Mid-tower · 3-side glass", 42_000, 600, 460, true, 430, 174, 360),
            new Case("case-h5", "NZXT H5 Flow", "NZXT H5 Flow", "Compact mid-tower", 26_000, 500, 430, false, 410, 170, 360),
            new Case("case-compact", "Compact case (example)", "Compact case", "Small tower", 18_000, 480, 420, false, 280, 150, 240)));
    }
}
