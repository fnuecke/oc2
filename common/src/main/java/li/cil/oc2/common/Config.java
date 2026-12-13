/* SPDX-License-Identifier: MIT */

package li.cil.oc2.common;

import li.cil.oc2.api.bus.device.vm.ArchitectureType;
import li.cil.oc2.common.config.*;
import li.cil.oc2.common.inet.util.AddressParseException;
import li.cil.oc2.common.inet.util.InternetUtils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.net.InetAddress;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@WorldRestart
@Type(ConfigType.SERVER)
public final class Config {
    private static final Logger LOGGER = LogManager.getLogger(Config.class);

    @Path("vm")
    public static long maxAllocatedMemory = 2L * 1024 * Constants.MEGABYTE;

    @Path("vm")
    @Min(0)
    @Comment({
        "Number of worker threads used to run virtual machines.",
        "Leave zero for automatic. Controls overall machine load. Server tick is not measurably",
        "impacted by virtual machines, this just controls overall maximum machine load."
    })
    public static int workerCount;

    @Path("vm")
    @Min(20)
    @Comment("Cycles a RISC-V computer may retire per second, i.e. its clock speed.")
    public static int riscvCycleBudgetPerSecond = 25_000_000;

    @Path("vm")
    @Min(20)
    @Comment("Cycles a Z80 computer may retire per second, i.e. its clock speed.")
    public static int z80CycleBudgetPerSecond = 4_000_000;

    @Path("vm")
    @Min(0)
    @Max(4000) // Sent to clients in one packet, 240 bytes per row.
    @Comment("Rows of output a terminal keeps for scrolling back. Zero disables the scrollback.")
    public static int terminalScrollbackLines = 1000;

    @Path("vm.sizes")
    @Min(1)
    @Comment("Capacity of small memory, in bytes.")
    public static int memorySmallSize = 2 * Constants.MEGABYTE;
    @Path("vm.sizes")
    @Min(1)
    @Comment("Capacity of medium memory, in bytes.")
    public static int memoryMediumSize = 4 * Constants.MEGABYTE;
    @Path("vm.sizes")
    @Min(1)
    @Comment("Capacity of large memory, in bytes.")
    public static int memoryLargeSize = 8 * Constants.MEGABYTE;
    @Path("vm.sizes")
    @Min(1)
    @Comment("Capacity of small hard drives, in bytes.")
    public static int hardDriveSmallSize = 2 * Constants.MEGABYTE;
    @Path("vm.sizes")
    @Min(1)
    @Comment("Capacity of medium hard drives, in bytes.")
    public static int hardDriveMediumSize = 4 * Constants.MEGABYTE;
    @Path("vm.sizes")
    @Min(1)
    @Comment("Capacity of large hard drives, in bytes.")
    public static int hardDriveLargeSize = 8 * Constants.MEGABYTE;
    @Path("vm.sizes")
    @Min(1)
    @Comment("Capacity of floppy disks, in bytes.")
    public static int floppySize = 512 * Constants.KILOBYTE;

    @Path("energy.blocks")
    public static double busCableEnergyPerTick = 0.1;
    @Path("energy.blocks")
    public static double busInterfaceEnergyPerTick = 0.5;
    @Path("energy.blocks")
    public static int computerEnergyStorage = 2000;
    @Path("energy.blocks")
    public static int chargerEnergyPerTick = 2500;
    @Path("energy.blocks")
    public static int chargerEnergyStorage = 10000;
    @Path("energy.blocks")
    public static int projectorEnergyPerTick = 20;
    @Path("energy.blocks")
    public static int projectorEnergyStorage = 2000;
    @Path("energy.blocks")
    public static int internetGatewayEnergyPerPacket = 20;
    @Path("energy.blocks")
    public static int internetGatewayEnergyStorage = 2000;

    @Path("energy.entities")
    public static double robotCpuEnergyMultiplier = 0.5;
    @Path("energy.entities")
    public static int robotEnergyStorage = 750000;

    @Path("energy.items")
    public static int riscvCpuEnergyPerTick = 10;
    @Path("energy.items")
    public static int z80CpuEnergyPerTick = 2;
    @Path("energy.items")
    public static double memoryEnergyPerMegabytePerTick = 0.5;
    @Path("energy.items")
    public static double hardDriveEnergyPerMegabytePerTick = 1;
    @Path("energy.items")
    public static int redstoneInterfaceCardEnergyPerTick = 1;
    @Path("energy.items")
    public static int serialInterfaceCardEnergyPerTick = 1;
    @Path("energy.items")
    public static int networkInterfaceEnergyPerTick = 2;
    @Path("energy.items")
    public static int networkTunnelEnergyPerTick = 3;
    @Path("energy.items")
    public static int fileImportExportCardEnergyPerTick = 1;
    @Path("energy.items")
    public static int soundCardEnergyPerTick = 1;
    @Path("energy.items")
    public static int blockOperationsModuleEnergyPerTick = 2;

    @Path("admin")
    public static UUID fakePlayerUUID = UUID.fromString("e39dd9a7-514f-4a2d-aa5e-b6030621416d");

    @Path("admin.storage")
    @Min(0)
    public static int maxBlobCount = 1024;
    @Path("admin.storage")
    @Min(0)
    public static int maxTrashedBlobCount = 64;
    @Path("admin.storage")
    @Min(0)
    public static int blobEvictionGraceHours = 24 * 7;
    @Path("admin.storage")
    @Min(0)
    public static int maxBlobCapacity = 16 * Constants.MEGABYTE;

    @Path("admin.network")
    public static int projectorAverageMaxBytesPerSecond = 160 * 1024;
    @Path("admin.network")
    public static int soundCardAverageMaxBytesPerSecond = 96 * 1024;
    @Path("admin.virtual_network")
    public static int ethernetFrameTimeToLive = 12;
    @Path("admin.virtual_network")
    public static int hubEthernetFramesPerTick = 32;

    @Path("admin.internet")
    @Comment({
        "Whether computers may open connections to the outside world.",
        "Traffic leaves from this server's address, so anything a computer reaches sees the",
        "connection as coming from the server, not from the player. The address and port filters",
        "below decide what is reachable; turn this off to refuse everything."
    })
    public static boolean internetEnabled = true;

    @Path("admin.internet")
    @Comment({
        "Addresses computers may NOT reach, as address (1.2.3.4), CIDR block (10.0.0.0/8),",
        "inclusive range (1.2.3.4-1.2.3.9), local interface (@eth0 or @2), or host name.",
        "Host names are re-resolved periodically.",
        "Loopback, multicast, broadcast and the cloud instance metadata address are always denied.",
        "The defaults add the private and link-local ranges. They cannot cover this server's own",
        "public address, which behind NAT is on none of its interfaces: add it by hand if computers",
        "must not dial back into services this machine hosts."
    })
    @ItemType(String.class)
    public static List<String> internetDeniedHosts = new ArrayList<>(List.of(
        "10.0.0.0/8",
        "100.64.0.0/10",
        "169.254.0.0/16",
        "172.16.0.0/12",
        "192.0.0.0/24",
        "192.168.0.0/16",
        "198.18.0.0/15",
        "192.88.99.0/24"
    ));

    @Path("admin.internet")
    @Comment({
        "Addresses computers MAY reach, in the same syntax as the denied list.",
        "Empty allows everything that is not denied. With any entry present, only listed addresses",
        "are permitted, minus anything the denied list covers."
    })
    @ItemType(String.class)
    public static List<String> internetAllowedHosts = new ArrayList<>();

    @Path("admin.internet")
    @Comment({
        "Deny every subnet this server's own network interfaces sit on.",
        "Re-resolved periodically so interfaces brought up later are covered, too."
    })
    public static boolean internetDenyLocalSubnets = true;

    @Path("admin.internet")
    @Comment("Ports computers may NOT connect to, as single ports or inclusive from-to ranges.")
    @ItemType(String.class)
    public static List<String> internetDeniedPorts = new ArrayList<>(List.of(
        "25", "465", "587",
        "137-139", "445",
        "1900",
        "3389",
        "11211"
    ));

    @Path("admin.internet")
    @Comment("Concurrent connections across the whole server.")
    @Min(1)
    @Max(4096)
    public static int internetSessionsTotal = 128;

    @Path("admin.internet")
    @Comment("Maximum throughput for one gateway, in bytes per second, each way.")
    @Min(30280)
    public static int internetBytesPerSecond = 64 * 1024;

    @Path("admin.internet")
    @Comment("Maximum throughput across all gateways on the server, in bytes per second, each way.")
    @Min(30280)
    public static int internetBytesPerSecondTotal = 512 * 1024;

    @Path("admin.vxlan")
    @Comment({
        "Whether VXLAN virtual networks are enabled. If disabled, only the default NAT internet mode is available.",
        "VXLAN is unauthenticated and unencrypted. Only allow peers on networks you trust: anyone who can reach the bind port,",
        "and spoof an allowed address can inject frames, and computers can send datagrams to any UDP port on an allowed peer.",
        "Each frame adds 50 bytes of overhead, so the underlay needs a MTU of at least 1500 bytes to carry a 1450 byte guest payload."
    })
    public static boolean vxlanEnabled;

    @Path("admin.vxlan")
    @Comment("The local address to bind VXLAN sockets to. The default (0.0.0.0) binds to all available IPv4 interfaces. To bind to all IPv6 interfaces instead, use (::).")
    public static String vxlanBindAddress = "0.0.0.0";

    @Path("admin.vxlan")
    @Comment("The local port to bind VXLAN sockets to.")
    @Min(1)
    @Max(65535)
    public static int vxlanBindPort = 4789;

    @Path("admin.vxlan")
    @Comment("The allowed peers for VXLAN that can be chosen by computers. If empty, VXLAN is disabled. The first peer is the default for new gateways. Peers are specified as an IPv4 address, e.g. 192.168.1.1 or IPv6 address, e.g. 2001:db8::1.")
    @ItemType(String.class)
    public static List<String> vxlanAllowedPeers = new ArrayList<>();

    public static int cpuFrequency(final ArchitectureType architecture) {
        return switch (architecture) {
            case RISCV -> riscvCycleBudgetPerSecond;
            case Z80 -> z80CycleBudgetPerSecond;
        };
    }

    public static int cpuEnergyPerTick(final ArchitectureType architecture) {
        return switch (architecture) {
            case RISCV -> riscvCpuEnergyPerTick;
            case Z80 -> z80CpuEnergyPerTick;
        };
    }

    public static boolean computersUseEnergy() {
        return computerEnergyStorage > 0;
    }

    public static boolean chargersUseEnergy() {
        return chargerEnergyPerTick > 0 && chargerEnergyStorage > 0;
    }

    public static boolean projectorsUseEnergy() {
        return projectorEnergyStorage > 0 && projectorEnergyPerTick > 0;
    }

    public static boolean robotsUseEnergy() {
        return robotEnergyStorage > 0;
    }

    public static boolean internetGatewaysUseEnergy() {
        return internetGatewayEnergyPerPacket > 0 && internetGatewayEnergyStorage > 0;
    }

    public static boolean isVxlanEnabled() {
        return vxlanEnabled && !parseVxlanAllowedPeers().isEmpty();
    }

    public static Set<InetAddress> parseVxlanAllowedPeers() {
        final Set<InetAddress> peers = new HashSet<>();
        for (final String peer : vxlanAllowedPeers) {
            try {
                peers.add(InternetUtils.parseInetAddress(peer));
            } catch (final AddressParseException e) {
                LOGGER.warn("Ignoring invalid VXLAN allowed peer '{}'.", peer, e);
            }
        }
        return peers;
    }
}
