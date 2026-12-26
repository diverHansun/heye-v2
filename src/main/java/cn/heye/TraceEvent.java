package cn.heye;

import jakarta.persistence.*;

@Entity
@Table(name = "trace_events")
public class TraceEvent {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    @ManyToOne(optional = false)
    @JoinColumn(name = "product_id")
    Product product;
    String eventDate;
    String stage;
    String detail;
    @ManyToOne(optional = false)
    @JoinColumn(name = "author_id")
    Account author;

    public Long getId() { return id; }
    public Product getProduct() { return product; }
    public String getEventDate() { return eventDate; }
    public String getStage() { return stage; }
    public String getDetail() { return detail; }
    public Account getAuthor() { return author; }

}
