package com.techdesk.demo;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.techdesk.asset.Asset;
import com.techdesk.asset.AssetRepository;
import com.techdesk.asset.AssetStatus;
import com.techdesk.asset.AssetType;
import com.techdesk.asset.IpAssignment;
import com.techdesk.asset.NetworkInterface;
import com.techdesk.asset.NetworkInterfaceRepository;
import com.techdesk.ticket.ActivityType;
import com.techdesk.ticket.Ticket;
import com.techdesk.ticket.TicketActivity;
import com.techdesk.ticket.TicketActivityRepository;
import com.techdesk.ticket.TicketCategory;
import com.techdesk.ticket.TicketCategoryRepository;
import com.techdesk.ticket.TicketComment;
import com.techdesk.ticket.TicketCommentRepository;
import com.techdesk.ticket.TicketPriority;
import com.techdesk.ticket.TicketRepository;
import com.techdesk.ticket.TicketStatus;
import com.techdesk.user.Role;
import com.techdesk.user.User;
import com.techdesk.user.UserRepository;

/**
 * Fills an EMPTY database with synthetic demo data for local development.
 *
 * <p>Runs only when {@code TECHDESK_DEMO_DATA_ENABLED=true}. All demo accounts use the password
 * from {@code TECHDESK_DEMO_PASSWORD}, so no credential is written in the source code.
 * Data is fictional: example.com addresses, private IP ranges (10.20.0.0/16) and locally
 * administered MAC addresses (prefix 02).
 */
@Component
@ConditionalOnProperty(name = "techdesk.demo-data.enabled", havingValue = "true")
public class DemoDataInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataInitializer.class);

    private final UserRepository userRepository;
    private final AssetRepository assetRepository;
    private final NetworkInterfaceRepository networkInterfaceRepository;
    private final TicketCategoryRepository categoryRepository;
    private final TicketRepository ticketRepository;
    private final TicketCommentRepository commentRepository;
    private final TicketActivityRepository activityRepository;
    private final PasswordEncoder passwordEncoder;
    private final String demoPassword;

    public DemoDataInitializer(UserRepository userRepository, AssetRepository assetRepository,
                               NetworkInterfaceRepository networkInterfaceRepository,
                               TicketCategoryRepository categoryRepository, TicketRepository ticketRepository,
                               TicketCommentRepository commentRepository, TicketActivityRepository activityRepository,
                               PasswordEncoder passwordEncoder,
                               @Value("${techdesk.demo-data.password}") String demoPassword) {
        this.userRepository = userRepository;
        this.assetRepository = assetRepository;
        this.networkInterfaceRepository = networkInterfaceRepository;
        this.categoryRepository = categoryRepository;
        this.ticketRepository = ticketRepository;
        this.commentRepository = commentRepository;
        this.activityRepository = activityRepository;
        this.passwordEncoder = passwordEncoder;
        this.demoPassword = demoPassword;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (userRepository.count() > 0) {
            log.info("Demo data skipped: the database already contains users");
            return;
        }
        if (demoPassword == null || demoPassword.length() < 8) {
            throw new IllegalStateException(
                    "TECHDESK_DEMO_PASSWORD must be set (at least 8 characters) when demo data is enabled");
        }

        String passwordHash = passwordEncoder.encode(demoPassword);
        User admin = userRepository.save(new User("admin@example.com", passwordHash, "Alex Morgan", Role.ADMIN, "IT"));
        User sam = userRepository.save(new User("sam.taylor@example.com", passwordHash, "Sam Taylor", Role.TECHNICIAN, "IT"));
        User jordan = userRepository.save(new User("jordan.lee@example.com", passwordHash, "Jordan Lee", Role.TECHNICIAN, "IT"));
        User riley = userRepository.save(new User("riley.chen@example.com", passwordHash, "Riley Chen", Role.USER, "Finance"));
        User casey = userRepository.save(new User("casey.novak@example.com", passwordHash, "Casey Novak", Role.USER, "Marketing"));

        LocalDate today = LocalDate.now();
        Asset rileyLaptop = asset("TD-LAP-0001", "Riley's laptop", AssetType.LAPTOP, AssetStatus.IN_USE, riley,
                "Finance office", today.minusYears(2), today.plusYears(1));
        Asset caseyLaptop = asset("TD-LAP-0002", "Casey's laptop", AssetType.LAPTOP, AssetStatus.IN_USE, casey,
                "Marketing office", today.minusYears(3), today.plusDays(20));
        Asset spareLaptop = asset("TD-LAP-0003", "Spare laptop", AssetType.LAPTOP, AssetStatus.IN_STOCK, null,
                "IT storage", today.minusMonths(6), today.plusYears(2));
        Asset fileServer = asset("TD-SRV-0001", "File server", AssetType.SERVER, AssetStatus.IN_USE, null,
                "Server room", today.minusYears(4), today.plusDays(12));
        Asset printer = asset("TD-PRN-0001", "2nd floor printer", AssetType.PRINTER, AssetStatus.IN_USE, null,
                "2nd floor", today.minusYears(5), today.minusYears(1));
        Asset coreSwitch = asset("TD-SWI-0001", "Core switch", AssetType.SWITCH, AssetStatus.IN_USE, null,
                "Server room", today.minusYears(4), today.plusYears(1));

        networkInterface(rileyLaptop, "Wi-Fi", "02:1A:2B:3C:4D:01", "10.20.30.101", IpAssignment.DHCP, "lap-0001");
        networkInterface(caseyLaptop, "Wi-Fi", "02:1A:2B:3C:4D:02", "10.20.30.102", IpAssignment.DHCP, "lap-0002");
        networkInterface(spareLaptop, "Ethernet", "02:1A:2B:3C:4D:03", null, IpAssignment.DHCP, null);
        networkInterface(fileServer, "eth0", "02:1A:2B:3C:4D:10", "10.20.0.10", IpAssignment.STATIC, "files");
        networkInterface(printer, "eth0", "02:1A:2B:3C:4D:20", "10.20.0.50", IpAssignment.STATIC, "printer-2f");
        networkInterface(coreSwitch, "mgmt0", "02:1A:2B:3C:4D:30", "10.20.0.2", IpAssignment.STATIC, "core-switch");

        Ticket wifi = ticket("Laptop does not connect to Wi-Fi",
                "Since this morning my laptop cannot join the office Wi-Fi.", TicketPriority.HIGH,
                "Network", riley, sam, rileyLaptop, TicketStatus.IN_PROGRESS);
        ticket("Printer shows a paper jam", "The 2nd floor printer reports a jam but no paper is stuck.",
                TicketPriority.MEDIUM, "Printing", casey, null, printer, TicketStatus.OPEN);
        ticket("Access to the shared Finance folder", "Please give me read access to the Finance share.",
                TicketPriority.LOW, "Account & Access", riley, jordan, null, TicketStatus.RESOLVED);
        ticket("Outlook keeps asking for my password", "The password prompt appears every few minutes.",
                TicketPriority.MEDIUM, "Email", casey, jordan, caseyLaptop, TicketStatus.OPEN);
        ticket("File server is slow in the morning", "Opening files takes more than a minute before 10:00.",
                TicketPriority.CRITICAL, "Network", riley, sam, fileServer, TicketStatus.ON_HOLD);

        commentRepository.save(new TicketComment(wifi, sam,
                "Could you forget the network and connect again? Let me know if that helps.", false));
        commentRepository.save(new TicketComment(wifi, sam,
                "Wi-Fi driver is outdated; update scheduled for tomorrow.", true));
        commentRepository.save(new TicketComment(wifi, riley, "That did not help, unfortunately.", false));

        log.info("Demo data created: 5 users ({} and others), 6 assets, 5 tickets", admin.getEmail());
    }

    private Asset asset(String tag, String name, AssetType type, AssetStatus status, User assignedUser,
                        String location, LocalDate purchased, LocalDate warrantyEnd) {
        Asset asset = new Asset(tag, name, type, status);
        asset.setAssignedUser(assignedUser);
        asset.setLocation(location);
        asset.setManufacturer("Example Corp");
        asset.setSerialNumber("SN-" + tag);
        asset.setPurchaseDate(purchased);
        asset.setWarrantyExpiresOn(warrantyEnd);
        return assetRepository.save(asset);
    }

    private void networkInterface(Asset asset, String name, String mac, String ip, IpAssignment assignment,
                                  String hostname) {
        NetworkInterface networkInterface = new NetworkInterface(asset);
        networkInterface.setInterfaceName(name);
        networkInterface.setMacAddress(mac);
        networkInterface.setIpAddress(ip);
        networkInterface.setIpAssignment(assignment);
        networkInterface.setHostname(hostname);
        networkInterfaceRepository.save(networkInterface);
    }

    private Ticket ticket(String title, String description, TicketPriority priority, String categoryName,
                          User requester, User assignee, Asset asset, TicketStatus status) {
        TicketCategory category = categoryRepository.findByNameIgnoreCase(categoryName)
                .orElseThrow(() -> new IllegalStateException("Missing category " + categoryName));
        Ticket ticket = new Ticket(title, description, priority, category, requester);
        ticket.setAssignee(assignee);
        ticket.setAsset(asset);
        ticket.setStatus(status);
        if (status == TicketStatus.RESOLVED) {
            ticket.setResolvedAt(Instant.now().plus(6, ChronoUnit.HOURS));
        }
        Ticket saved = ticketRepository.save(ticket);

        activityRepository.save(new TicketActivity(saved, requester, ActivityType.CREATED, null, TicketStatus.OPEN.name()));
        if (assignee != null) {
            activityRepository.save(new TicketActivity(saved, assignee, ActivityType.ASSIGNED, null, assignee.getFullName()));
        }
        if (status != TicketStatus.OPEN) {
            activityRepository.save(new TicketActivity(saved, assignee, ActivityType.STATUS_CHANGED,
                    TicketStatus.OPEN.name(), status.name()));
        }
        return saved;
    }
}
