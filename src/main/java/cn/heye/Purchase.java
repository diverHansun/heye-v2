package cn.heye;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "purchases")
public class Purchase {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    @Version
    long version;
    String number;
    @ManyToOne(optional = false)
    @JoinColumn(name = "buyer_id")
    Account buyer;
    @ManyToOne(optional = false)
    @JoinColumn(name = "seller_id")
    Account seller;
    String createdAt;
    Long paymentDueAt;
    boolean timedOut;
    String recipient;
    String phone;
    String address;
    long totalCents;
    @Enumerated(EnumType.STRING)
    State state;
    String tracking;

    public Long getId() { return id; }
    public String getNumber() { return number; }
    public Account getBuyer() { return buyer; }
    public Account getSeller() { return seller; }
    public String getCreatedAt() { return createdAt; }
    public boolean isTimedOut() { return timedOut; }
    public String getPaymentDeadline() {
        return paymentDueAt == null ? null : Instant.ofEpochMilli(paymentDueAt).atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
    }
    boolean overdue(long now) {
        return state == State.PENDING && paymentDueAt != null && paymentDueAt <= now;
    }
    public String getRecipient() { return recipient; }
    public String getPhone() { return phone; }
    public String getAddress() { return address; }
    public long getTotalCents() { return totalCents; }
    public State getState() { return state; }
    public String getTracking() { return tracking; }

    @OneToMany(mappedBy = "purchase", cascade = CascadeType.PERSIST)
    @OrderBy("id")
    List<OrderLine> lines = new ArrayList<>();

    public List<OrderLine> getLines() { return lines; }
    public java.math.BigDecimal getTotal() { return java.math.BigDecimal.valueOf(totalCents, 2); }

    public enum State {
        PENDING("待付款"), PAID("待发货"), SHIPPED("待收货"), DONE("已完成"), CANCELLED("已取消");
        private final String label;
        State(String label) { this.label = label; }
        public String getLabel() { return label; }
    }
}
