package cn.heye.model;

import jakarta.persistence.*;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "purchases")
public class Purchase {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Version private long version;
    private String number;

    @ManyToOne(optional = false)
    @JoinColumn(name = "buyer_id")
    private Account buyer;

    @ManyToOne(optional = false)
    @JoinColumn(name = "seller_id")
    private Account seller;

    private String createdAt;
    private Long paymentDueAt;
    private boolean timedOut;
    private String recipient;
    private String phone;
    private String address;
    private long totalCents;

    @Enumerated(EnumType.STRING)
    private State state;

    private String tracking;

    protected Purchase() {}

    public Purchase(
            String number,
            Account buyer,
            Account seller,
            String createdAt,
            long paymentDueAt,
            String recipient,
            String phone,
            String address) {
        this.number = number;
        this.buyer = buyer;
        this.seller = seller;
        this.createdAt = createdAt;
        this.paymentDueAt = paymentDueAt;
        this.recipient = recipient;
        this.phone = phone;
        this.address = address;
        this.state = State.PENDING;
    }

    public void addLine(Product product, int quantity) {
        OrderLine line = new OrderLine(this, product, quantity);
        lines.add(line);
        totalCents += (long) line.getUnitCents() * quantity;
    }

    public void cancel(boolean timedOut) {
        this.timedOut = timedOut;
        state = State.CANCELLED;
    }

    public void pay() {
        state = State.PAID;
    }

    public void ship(String tracking) {
        this.tracking = tracking;
        state = State.SHIPPED;
    }

    public void receive() {
        state = State.DONE;
    }

    public Long getId() {
        return id;
    }

    public String getNumber() {
        return number;
    }

    public Account getBuyer() {
        return buyer;
    }

    public Account getSeller() {
        return seller;
    }

    public String getCreatedAt() {
        return createdAt;
    }

    public boolean isTimedOut() {
        return timedOut;
    }

    public String getPaymentDeadline() {
        return paymentDueAt == null
                ? null
                : Instant.ofEpochMilli(paymentDueAt)
                        .atZone(ZoneId.systemDefault())
                        .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
    }

    public boolean overdue(long now) {
        return state == State.PENDING && paymentDueAt != null && paymentDueAt <= now;
    }

    public String getRecipient() {
        return recipient;
    }

    public String getPhone() {
        return phone;
    }

    public String getAddress() {
        return address;
    }

    public long getTotalCents() {
        return totalCents;
    }

    public State getState() {
        return state;
    }

    public String getTracking() {
        return tracking;
    }

    @OneToMany(mappedBy = "purchase", cascade = CascadeType.PERSIST)
    @OrderBy("id")
    private List<OrderLine> lines = new ArrayList<>();

    public List<OrderLine> getLines() {
        return lines;
    }

    public java.math.BigDecimal getTotal() {
        return java.math.BigDecimal.valueOf(totalCents, 2);
    }

    public enum State {
        PENDING("待付款"),
        PAID("待发货"),
        SHIPPED("待收货"),
        DONE("已完成"),
        CANCELLED("已取消");
        private final String label;

        State(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }
}
