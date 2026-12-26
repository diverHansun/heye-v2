package cn.heye;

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
    @Autowired Accounts accounts;
    @Autowired MockMvc mvc;
    @Autowired Catalog catalog;
    @Autowired TradeService trades;
    @Autowired Inbox inbox;
    @Autowired ReviewService reviews;
    @Autowired JdbcTemplate db;
    @Autowired DatabaseUpgrade upgrade;
    private static final TradeService.Shipping ADDRESS=new TradeService.Shipping("小禾","13800000000","虚构市演示街一号");

    private Account of(String name) { return accounts.findByUsername(name).orElseThrow(); }
    private ResultActions as(String name,MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.with(user(name).roles(of(name).role)).with(csrf()));
    }
    private Purchase buy(long productId) {
        Account buyer=of("buyer");
        trades.place(buyer,List.of(new Basket.Row(catalog.get(productId),1)),ADDRESS);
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
        trades.customerAction(of("buyer"),o.id,"pay");
        as("field",get("/notifications/unread")).andExpect(jsonPath("$.count").value(2));
        var id=inbox.badge(owner).latest();
        as("garden",post("/notifications/"+id+"/read")).andExpect(status().isNotFound());
        as("field",post("/notifications/"+id+"/open")).andExpect(redirectedUrl("/manage/orders#sale-"+o.id));
        assertThat(inbox.badge(owner).count()).isOne();
        as("field",post("/notifications/read-all")).andExpect(redirectedUrl("/notifications"));
        upgrade.run(null);
        assertThat(inbox.badge(owner).count()).isZero();
        assertThat(inbox.messages(owner,false,-1)).hasSize(2);
        as("field",get("/farmer/dashboard")).andExpect(content().string(containsString(o.number)));
        as("farmer",get("/farmer/dashboard")).andExpect(content().string(not(containsString(o.number))));
        as("field",get("/manage/orders?today=true&state=PAID")).andExpect(content().string(containsString(o.number)));
        db.update("update purchases set created_at='2020-01-01 10:00' where id=?",o.id);
        as("field",get("/manage/orders?today=true")).andExpect(content().string(not(containsString(o.number))));
        as("field",get("/manage/orders?state=PAID")).andExpect(content().string(containsString(o.number)));
    }

    @Test void confirmedBuyerReviewsOnceAndModeratorCanRestore() throws Exception {
        var o=buy(2);
        long line=o.lines.get(0).id;
        String write="/reviews/new?line="+line;
        as("buyer",get(write)).andExpect(redirectedUrl("/orders"));
        as("admin",get(write)).andExpect(status().isForbidden());
        trades.customerAction(of("buyer"),o.id,"pay");
        trades.ship(of("farmer"),o.id,"HY20260001");
        trades.customerAction(of("buyer"),o.id,"receive");
        as("buyer",get("/orders")).andExpect(content().string(containsString("评价商品")));
        as("buyer",get(write)).andExpect(status().isOk()).andExpect(content().string(containsString("5 星")));
        Account buyer=of("buyer");
        assertThatThrownBy(()->reviews.submit(buyer,line,0,"评分错误")).isInstanceOf(Problem.class);
        assertThatThrownBy(()->reviews.submit(buyer,line,4,"   ")).isInstanceOf(Problem.class);
        as("buyer",post("/reviews").param("line",String.valueOf(line)).param("rating","5").param("content","好吃 <果香>"))
            .andExpect(redirectedUrl("/reviews"));
        assertThatThrownBy(()->reviews.submit(buyer,line,4,"重复")).isInstanceOf(Problem.class);
        long review=reviews.mine(buyer).get(0).id;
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
        var rows=List.of(new Basket.Row(p,1),new Basket.Row(catalog.get(5),99));
        assertThatThrownBy(()->trades.place(of("buyer"),rows,ADDRESS)).isInstanceOf(Problem.class);
        assertThat(inbox.badge(owner).count()).isZero();
        var o=buy(4);
        assertThat(inbox.messages(owner,false,-1)).extracting(Inbox.Message::title).containsExactly("收到新订单","库存预警");
        catalog.changeLimit(owner,4,63);
        assertThat(inbox.badge(owner).count()).isEqualTo(2);
        trades.customerAction(of("buyer"),o.id,"cancel");
        assertThat(inbox.badge(owner).title()).contains("已取消");
        assertThat(catalog.get(4).isLow()).isFalse();
        catalog.changeOffer(owner,4,new BigDecimal("20.10"),50,true,catalog.get(4).version);
        assertThat(inbox.messages(owner,false,-1).stream().filter(m->m.title().equals("库存预警")).count()).isEqualTo(2);
    }

    @Test void adminManagesAccountsWithoutLosingHistory() throws Exception {
        as("admin",post("/admin/accounts/6/status").param("enabled","false")).andExpect(status().isForbidden());
        as("admin",post("/admin/farmers").param("username","newfarm").param("nickname","试验果园")
            .param("intro","经营介绍").param("password","tryFarm123")).andExpect(redirectedUrl("/admin/farmers"));
        var farm=of("newfarm");
        assertThat(farm.role).isEqualTo("FARMER");
        as("admin",post("/admin/farmers/"+farm.id).param("nickname","新果园").param("intro","新介绍"))
            .andExpect(redirectedUrl("/admin/farmers"));
        as("admin",get("/admin/farmers?q=newfarm")).andExpect(content().string(containsString("新果园")));
        as("admin",post("/admin/accounts/5/status").param("enabled","false")).andExpect(redirectedUrl("/admin/farmers"));
        mvc.perform(get("/login")).andExpect(content().string(not(containsString("data-username=\"garden\""))));
        assertThat(catalog.search("","",5L)).isEmpty();
        assertThat(catalog.trace("HY202607").steps()).isNotEmpty();
        assertThatThrownBy(()->buy(7)).isInstanceOf(Problem.class);
        as("garden",get("/farmer/dashboard")).andExpect(status().isForbidden());
        mvc.perform(post("/login").with(csrf()).param("username","garden").param("password","farm1234"))
            .andExpect(redirectedUrl("/login?failed"));
        as("admin",post("/admin/accounts/5/status").param("enabled","true")).andExpect(redirectedUrl("/admin/farmers"));
        assertThat(catalog.search("","",5L)).isNotEmpty();
    }
}
