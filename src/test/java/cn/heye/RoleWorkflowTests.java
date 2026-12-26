package cn.heye;

import cn.heye.config.PaymentConfig;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import cn.heye.model.Account;
import cn.heye.model.Product;
import cn.heye.model.Purchase;
import cn.heye.repository.AccountRepository;
import cn.heye.exception.BusinessException;
import cn.heye.service.ProductService;
import cn.heye.dto.request.ShippingRequest;
import cn.heye.service.OrderService;
import cn.heye.service.ReviewService;
import cn.heye.session.ShoppingCart;
import cn.heye.dto.NotificationMessage;
import cn.heye.service.NotificationService;
import cn.heye.database.DatabaseUpgrade;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.assertj.core.api.Assertions.*;
import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={
    "spring.datasource.url=jdbc:sqlite:file:heye-role-test?mode=memory&cache=shared&foreign_keys=on",
    "heye.cache.enabled=false"
})
@AutoConfigureMockMvc
class RoleWorkflowTests {
    @Autowired AccountRepository accounts;
    @Autowired MockMvc mvc;
    @Autowired ProductService catalog;
    @Autowired OrderService trades;
    @Autowired NotificationService inbox;
    @Autowired ReviewService reviews;
    @Autowired JdbcTemplate db;
    @Autowired DatabaseUpgrade upgrade;
    private static final ShippingRequest ADDRESS=new ShippingRequest("小禾","13800000000","虚构市演示街一号");

    private Account of(String name) { return accounts.findByUsername(name).orElseThrow(); }
    private ResultActions as(String name,MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.with(user(name).roles(of(name).getRole())).with(csrf()));
    }
    private Purchase buy(long productId) {
        Account buyer=of("buyer");
        trades.place(buyer,List.of(new ShoppingCart.Row(catalog.get(productId),1)),ADDRESS);
        return trades.own(buyer).get(0);
    }

    @Test void dashboardsAndRoleBoundaries() throws Exception {
        as("buyer",get("/welcome")).andExpect(redirectedUrl("/"));
        as("farmer",get("/welcome")).andExpect(redirectedUrl("/farmer/dashboard"));
        as("admin",get("/welcome")).andExpect(redirectedUrl("/admin/dashboard"));
        as("buyer",get("/farmer/dashboard")).andExpect(status().isForbidden());
        as("buyer",get("/notifications/unread")).andExpect(status().isForbidden());
        as("field",get("/admin/users")).andExpect(status().isForbidden());
        for (String url:List.of("/admin/dashboard","/admin/statistics?days=30","/admin/reviews","/admin/users","/admin/farmers"))
            as("admin",get(url)).andExpect(status().isOk());
        for (String url:List.of("/farmer/dashboard","/farmer/statistics","/farmer/reviews","/farmer/profile","/notifications"))
            as("field",get(url)).andExpect(status().isOk());
    }

    @Test void orderNoticesSurviveRestartAndCannotBeReadByOthers() throws Exception {
        var o=buy(1);
        Account owner=of("field");
        assertThat(inbox.badge(owner).count()).isOne();
        trades.customerAction(of("buyer"),o.getId(),"pay");
        as("field",get("/notifications/unread")).andExpect(jsonPath("$.count").value(2));
        var id=inbox.badge(owner).latest();
        as("garden",post("/notifications/"+id+"/read")).andExpect(status().isNotFound());
        as("field",post("/notifications/"+id+"/open")).andExpect(redirectedUrl("/manage/orders#sale-"+o.getId()));
        assertThat(inbox.badge(owner).count()).isOne();
        as("field",post("/notifications/read-all")).andExpect(redirectedUrl("/notifications"));
        upgrade.run(null);
        assertThat(inbox.badge(owner).count()).isZero();
        assertThat(inbox.messages(owner,false,-1)).hasSize(2);
        as("field",get("/farmer/dashboard")).andExpect(content().string(containsString(o.getNumber())));
        as("farmer",get("/farmer/dashboard")).andExpect(content().string(not(containsString(o.getNumber()))));
        as("field",get("/manage/orders?today=true&state=PAID")).andExpect(content().string(containsString(o.getNumber())));
        db.update("update purchases set created_at='2020-01-01 10:00' where id=?",o.getId());
        as("field",get("/manage/orders?today=true")).andExpect(content().string(not(containsString(o.getNumber()))));
        as("field",get("/manage/orders?state=PAID")).andExpect(content().string(containsString(o.getNumber())));
    }

    @Test void confirmedBuyerReviewsOnceAndModeratorCanRestore() throws Exception {
        var o=buy(2);
        long line=o.getLines().get(0).getId();
        String write="/reviews/new?line="+line;
        as("buyer",get(write)).andExpect(redirectedUrl("/orders"));
        as("admin",get(write)).andExpect(status().isForbidden());
        trades.customerAction(of("buyer"),o.getId(),"pay");
        trades.ship(of("farmer"),o.getId(),"HY20260001");
        trades.customerAction(of("buyer"),o.getId(),"receive");
        as("buyer",get("/orders")).andExpect(content().string(containsString("评价商品")));
        as("buyer",get(write)).andExpect(status().isOk()).andExpect(content().string(containsString("5 星")));
        for (String id : List.of(String.valueOf(line), "0x" + Long.toHexString(line))) {
            as("buyer",post("/reviews").param("line",id).param("rating","0").param("content","评分错误"))
                .andExpect(redirectedUrl(write)).andExpect(flash().attributeExists("warning"));
        }
        Account buyer=of("buyer");
        assertThatThrownBy(()->reviews.submit(buyer,line,0,"评分错误")).isInstanceOf(BusinessException.class);
        assertThatThrownBy(()->reviews.submit(buyer,line,4,"   ")).isInstanceOf(BusinessException.class);
        as("buyer",post("/reviews").param("line",String.valueOf(line)).param("rating","5").param("content","好吃 <果香>"))
            .andExpect(redirectedUrl("/reviews"));
        assertThatThrownBy(()->reviews.submit(buyer,line,4,"重复")).isInstanceOf(BusinessException.class);
        long review=reviews.mine(buyer).get(0).getId();
        assertThat(reviews.product(2).average()).isEqualByComparingTo("5.0");
        as("buyer",get("/reviews")).andExpect(content().string(containsString("好吃 &lt;果香&gt;")));
        as("farmer",get("/farmer/reviews")).andExpect(content().string(containsString("好吃")));
        as("grain",get("/farmer/reviews")).andExpect(content().string(not(containsString("好吃"))));
        assertThat(inbox.badge(of("farmer")).title()).isEqualTo("收到新评价");
        String url="/admin/reviews/"+review+"/visibility";
        as("farmer",post(url).param("hidden","true")).andExpect(status().isForbidden());
        as("admin",post(url).param("hidden","true")).andExpect(redirectedUrl("/admin/reviews"));
        mvc.perform(get("/products/2")).andExpect(content().string(not(containsString("好吃"))));
        assertThat(reviews.product(2).average()).isNull();
        as("admin",post(url).param("hidden","false")).andExpect(redirectedUrl("/admin/reviews"));
        mvc.perform(get("/products/2")).andExpect(content().string(containsString("好吃 &lt;果香&gt;")));
        as("buyer",get("/orders")).andExpect(content().string(containsString("已评价")));
    }

    @Test void lowStockNotifiesOnlyOnceUntilRestockedAndRollbackLeavesNoMessage() throws Exception {
        Account owner=of("grain");
        Product p=catalog.get(4);
        as("field",post("/manage/items/4/limit").param("limit","50")).andExpect(status().isForbidden());
        as("grain",post("/manage/items/4/limit").param("limit","63")).andExpect(redirectedUrl("/manage/items/4"));
        var rows=List.of(new ShoppingCart.Row(p,1),new ShoppingCart.Row(catalog.get(5),99));
        assertThatThrownBy(()->trades.place(of("buyer"),rows,ADDRESS)).isInstanceOf(BusinessException.class);
        assertThat(inbox.badge(owner).count()).isZero();
        var o=buy(4);
        assertThat(inbox.messages(owner,false,-1)).extracting(NotificationMessage::title).containsExactly("收到新订单","库存预警");
        catalog.changeLimit(owner,4,63);
        assertThat(inbox.badge(owner).count()).isEqualTo(2);
        trades.customerAction(of("buyer"),o.getId(),"cancel");
        assertThat(inbox.badge(owner).title()).contains("已取消");
        assertThat(catalog.get(4).isLow()).isFalse();
        catalog.changeOffer(owner,4,new BigDecimal("20.10"),50,true,catalog.get(4).getVersion());
        assertThat(inbox.messages(owner,false,-1).stream().filter(m->m.title().equals("库存预警")).count()).isEqualTo(2);
    }

    @Test void adminManagesAccountsWithoutLosingHistory() throws Exception {
        as("admin",post("/admin/accounts/6/status").param("enabled","false")).andExpect(status().isForbidden());
        as("admin",post("/admin/farmers").param("username","newfarm").param("nickname","试验果园")
            .param("intro","经营介绍").param("password","tryFarm123")).andExpect(redirectedUrl("/admin/farmers"));
        var farm=of("newfarm");
        assertThat(farm.getRole()).isEqualTo("FARMER");
        as("admin",post("/admin/farmers/"+farm.getId()).param("nickname","新果园").param("intro","新介绍"))
            .andExpect(redirectedUrl("/admin/farmers"));
        as("admin",get("/admin/farmers?q=newfarm")).andExpect(content().string(containsString("新果园")));
        as("admin",post("/admin/accounts/5/status").param("enabled","false")).andExpect(redirectedUrl("/admin/farmers"));
        mvc.perform(get("/login")).andExpect(content().string(not(containsString("data-username=\"garden\""))));
        assertThat(catalog.search("","",5L)).isEmpty();
        assertThat(catalog.trace("HY202607").steps()).isNotEmpty();
        assertThatThrownBy(()->buy(7)).isInstanceOf(BusinessException.class);
        as("garden",get("/farmer/dashboard")).andExpect(status().isForbidden());
        mvc.perform(post("/login").with(csrf()).param("username","garden").param("password","farm1234"))
            .andExpect(redirectedUrl("/login?failed"));
        as("admin",post("/admin/accounts/5/status").param("enabled","true")).andExpect(redirectedUrl("/admin/farmers"));
        assertThat(catalog.search("","",5L)).isNotEmpty();
    }

    @Test void validationReturnsToTheOriginalForm() throws Exception {
        as("admin",post("/admin/farmers").param("username","farmer").param("nickname","重复")
            .param("intro","介绍").param("password","tryFarm123"))
            .andExpect(redirectedUrl("/admin/farmers")).andExpect(flash().attributeExists("warning"));
        as("admin",post("/admin/farmers/2").param("nickname","").param("intro","介绍"))
            .andExpect(redirectedUrl("/admin/farmers")).andExpect(flash().attributeExists("warning"));
        as("farmer",post("/farmer/profile").param("nickname","").param("intro","介绍"))
            .andExpect(redirectedUrl("/farmer/profile")).andExpect(flash().attributeExists("warning"));
        as("farmer",post("/manage/new").param("stock","1").param("category","无效").param("picture","tea"))
            .andExpect(redirectedUrl("/manage/new")).andExpect(flash().attributeExists("warning"));
        as("admin",post("/manage/items/1/limit").param("limit","-1"))
            .andExpect(redirectedUrl("/manage/items/1")).andExpect(flash().attributeExists("warning"));
        mvc.perform(get("/trace").param("code","!"))
            .andExpect(redirectedUrl("/trace")).andExpect(flash().attributeExists("warning"));
    }

    @Test void legacyDatabaseUpgradeCanRunTwice(@Autowired PaymentConfig payment) throws Exception {
        try (var source = new SingleConnectionDataSource("jdbc:sqlite::memory:", true)) {
            var legacy = new JdbcTemplate(source);
            new ResourceDatabasePopulator(new ClassPathResource("db/schema.sql")).execute(source);
            legacy.execute("ALTER TABLE accounts DROP COLUMN enabled");
            legacy.execute("ALTER TABLE products DROP COLUMN low_stock_limit");
            legacy.execute("ALTER TABLE products DROP COLUMN version");
            legacy.execute("ALTER TABLE purchases DROP COLUMN version");
            legacy.execute("ALTER TABLE purchases DROP COLUMN payment_due_at");
            legacy.execute("ALTER TABLE purchases DROP COLUMN timed_out");
            new ResourceDatabasePopulator(new ClassPathResource("db/data.sql")).execute(source);
            legacy.update("""
                INSERT INTO purchases(number,buyer_id,seller_id,created_at,recipient,phone,address,total_cents,state)
                VALUES ('OLD',1,2,'2025-01-01 12:00','小禾','13800000000','演示地址',100,'PENDING')
                """);
            var migration = new DatabaseUpgrade(source, payment);
            migration.run(null);
            assertThat(legacy.queryForObject("SELECT enabled FROM accounts WHERE id=1", Integer.class)).isOne();
            assertThat(legacy.queryForObject("SELECT low_stock_limit FROM products WHERE id=1 AND version=0", Integer.class)).isEqualTo(10);
            String deadline = "SELECT payment_due_at FROM purchases WHERE number='OLD' AND timed_out=0 AND version=0";
            assertThat(legacy.queryForObject(deadline, Long.class)).isPositive();
            legacy.update("UPDATE purchases SET payment_due_at=123 WHERE number='OLD'");
            migration.run(null);
            assertThat(legacy.queryForObject(deadline, Long.class)).isEqualTo(123L);
            assertThat(legacy.queryForObject("SELECT count(*) FROM notifications WHERE event_key LIKE 'ORDER:%'", Integer.class)).isOne();
        }
    }
}
