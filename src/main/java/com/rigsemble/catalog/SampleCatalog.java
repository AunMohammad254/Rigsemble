package com.rigsemble.catalog;

import java.util.List;

/** The sample parts and sample prices shown in the app. */
public final class SampleCatalog {

    private SampleCatalog() {
    }

    public static Catalog create() {
        return new Catalog(List.of(
            new Cpu("cpu-7800x3d", "AMD Ryzen 7 7800X3D", "Ryzen 7 7800X3D", "8C/16T · AM5 · 120W", 112_000, Socket.AM5, 120, 92),
            new Cpu("cpu-7600", "AMD Ryzen 5 7600", "Ryzen 5 7600", "6C/12T · AM5 · 65W", 58_500, Socket.AM5, 65, 68),
            new Cpu("cpu-14700k", "Intel Core i7-14700K", "Core i7-14700K", "20C/28T · LGA1700 · 253W", 118_000, Socket.LGA1700, 253, 90),

            new Gpu("gpu-rtx-4070s", "GeForce RTX 4070 Super", "RTX 4070 Super 12GB", "12GB GDDR6X · 220W", 189_000, 220, 72, 300, 40, 2),
            new Gpu("gpu-rx-7800xt", "Radeon RX 7800 XT", "RX 7800 XT 16GB", "16GB GDDR6 · 263W", 162_000, 263, 69, 322, 46, 2),
            new Gpu("gpu-rtx-4090", "GeForce RTX 4090", "RTX 4090 24GB", "24GB GDDR6X · 450W", 585_000, 450, 100, 372, 60, 3),

            new Motherboard("mb-b650", "MSI MAG B650 Tomahawk", "B650 Tomahawk", "AM5 · ATX · 4× DDR5", 72_000, Socket.AM5),
            new Motherboard("mb-z790", "ASUS Prime Z790-P", "Prime Z790-P", "LGA1700 · ATX · 4× DDR5", 68_000, Socket.LGA1700),

            new Memory("ram-32", "32GB DDR5-6000 CL30", "32GB DDR5-6000 CL30", "2×16GB · 2 slots free", 34_500, 32, 72),
            new Memory("ram-64", "64GB DDR5-6000 CL30", "64GB DDR5-6000 CL30", "2×32GB · 2 slots free", 66_000, 64, 96),

            new Storage("ssd-990pro", "Samsung 990 Pro 2TB", "Samsung 990 Pro 2TB", "NVMe Gen4 · 7,450 MB/s", 41_000),
            new Storage("ssd-sn770", "WD Black SN770 1TB", "WD Black SN770 1TB", "NVMe Gen4 · 5,150 MB/s", 21_500),

            new PowerSupply("psu-750", "Corsair RM750e", "Corsair RM750e", "750W · 80+ Gold", 29_000, 750, 150),
            new PowerSupply("psu-1000", "Corsair RM1000x", "Corsair RM1000x", "1000W · 80+ Gold", 46_000, 1000, 190),

            new Case("case-o11", "Lian Li O11 Vision", "Lian Li O11 Vision", "Mid-tower · 3-side glass", 42_000, 600, 460, true),
            new Case("case-h5", "NZXT H5 Flow", "NZXT H5 Flow", "Compact mid-tower", 26_000, 500, 430, false)));
    }
}
