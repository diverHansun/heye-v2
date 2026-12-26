package cn.heye;

import cn.heye.model.Account;
import cn.heye.model.Purchase;
import cn.heye.model.TraceFlow;
import cn.heye.repository.AccountRepository;
import cn.heye.exception.BusinessException;
import cn.heye.service.ProductService;
import cn.heye.dto.request.ShippingRequest;
import cn.heye.service.OrderService;
import cn.heye.session.ShoppingCart;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.*;
import java.util.stream.Stream;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import static org.assertj.core.api.Assertions.*;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={
    "spring.datasource.url=jdbc:sqlite:file:heye-test?mode=memory&cache=shared&foreign_keys=on",
    "heye.cache.enabled=false"
})
@AutoConfigureMockMvc
class HeyeApplicationTests {
    @Autowired MockMvc mvc;
    @Autowired ProductService catalog;
    @Autowired AccountRepository accounts;
    @Autowired OrderService trade;
    @Autowired DataSource db;

    private Account account(String name) { return accounts.findByUsername(name).orElseThrow(); }
    private static final ShippingRequest ADDRESS = new ShippingRequest("小禾","13800000000","演示市演示路一号");

    private ResultActions as(String name, MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.with(user(name).roles(account(name).getRole())).with(csrf()));
    }

    @Test void sqliteAndPublicPages() throws Exception {
        try (var connection=db.getConnection(); var st=connection.createStatement()) {
            assertThat(connection.getMetaData().getDatabaseProductName()).contains("SQLite");
            assertThat(st.executeQuery("pragma foreign_keys").getInt(1)).isEqualTo(1);
        }
        for (String path : List.of("/","/farms","/login","/register","/products/2","/cart","/?farm=2"))
            mvc.perform(get(path)).andExpect(status().isOk());
        mvc.perform(get("/").param("q","赣州").param("category","时令鲜果"))
            .andExpect(content().string(containsString("赣南纽荷尔脐橙")))
            .andExpect(content().string(org.hamcrest.Matchers.not(containsString("丹东红颜草莓"))));
        mvc.perform(get("/trace").param("code","hy202602"))
            .andExpect(content().string(containsString("品质检查")));
        mvc.perform(get("/trace/HY202602/qr")).andExpect(content().contentType("image/png"));
        mvc.perform(get("/trace").param("code","NO-SUCH-CODE")).andExpect(redirectedUrl("/trace"));
    }

    @Test void signupLoginAndSecurity() throws Exception {
        mvc.perform(post("/register").with(csrf()).param("username","testbuyer").param("nickname","新用户")
            .param("password","test-pass").param("role","ADMIN")).andExpect(redirectedUrl("/login"));
        assertThat(account("testbuyer").getRole()).isEqualTo("BUYER");
        assertThat(account("testbuyer").getPasswordHash()).doesNotContain("test-pass");
        mvc.perform(post("/login").with(csrf()).param("username","testbuyer").param("password","test-pass"))
            .andExpect(redirectedUrl("/welcome"));
        mvc.perform(post("/cart/1").param("count","1")).andExpect(status().isForbidden());
        as("buyer",get("/manage")).andExpect(status().isForbidden());
        as("farmer",get("/manage/items/1")).andExpect(status().isForbidden());
        as("farmer",post("/manage/items/1").param("price","1.2").param("stock","10")).andExpect(status().isForbidden());
        as("admin",get("/manage")).andExpect(status().isOk());
    }

    @Test void localDemoAccountsAreUsableAndLimitedToLogin() throws Exception {
        var login=mvc.perform(get("/login")).andExpect(status().isOk()).andReturn().getResponse()
            .getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        for (String name:List.of("buyer","farmer","field","grain","garden","admin")) {
            String pass=switch (name) {
                case "buyer" -> "buyer123";
                case "admin" -> "admin123";
                default -> "farm1234";
            };
            assertThat(login).contains("data-username=\""+name+"\"","data-password=\""+pass+"\"");
            mvc.perform(post("/login").with(csrf()).param("username",name).param("password",pass))
                .andExpect(redirectedUrl("/welcome"));
        }
        mvc.perform(get("/register")).andExpect(content().string(org.hamcrest.Matchers.not(containsString("admin123"))));
        mvc.perform(get("/login").with(r->{r.setRemoteAddr("192.0.2.12");return r;}))
            .andExpect(content().string(org.hamcrest.Matchers.not(containsString("data-password="))));
    }

    @Test void registrationOfNewBatchAndTraceHistory() throws Exception {
        as("farmer",get("/manage/new")).andExpect(status().isOk());
        var result=as("farmer",post("/manage/new").param("owner","3").param("name","果园春橙")
            .param("picture","orange").param("spec","2 斤").param("price","20.80").param("stock","8")
            .param("origin","赣南").param("date",LocalDate.now().toString()).param("category","时令鲜果")
            .param("description","自然成熟").param("firstRecord","春橙定植"))
            .andExpect(status().is3xxRedirection()).andReturn();
        var path=result.getResponse().getRedirectedUrl();
        assertThat(path).startsWith("/manage/items/");
        var p=catalog.get(Long.parseLong(path.substring(path.lastIndexOf('/')+1)));
        assertThat(p.getOwner().getUsername()).isEqualTo("farmer");
        as("farmer",get(path)).andExpect(status().isOk());
        as("farmer",post(path+"/events").param("date",LocalDate.now().toString()).param("stage","品质检查")
            .param("detail","抽检并留样")).andExpect(redirectedUrl(path));
        as("farmer",post(path).param("price","21.50").param("stock","5")).andExpect(redirectedUrl(path));
        assertThat(catalog.search("果园春橙","",null)).isEmpty();
        assertThat(catalog.trace(p.getCode()).steps()).hasSize(2);
        assertThat(catalog.trace(p.getCode()).product().price()).isEqualByComparingTo("21.50");
    }

    @Test void eachSampleBatchHasItsOwnFlowAndDates() throws Exception {
        var starts=new java.util.HashSet<String>();
        var ends=new java.util.HashSet<String>();
        var flows=new java.util.HashSet<List<String>>();
        int total=0;
        for (long id=1;id<=9;id++) {
            var p=catalog.get(id);
            assertThat(p.getCode()).isEqualTo("HY20260"+id);
            var batch=catalog.trace(p.getCode());
            assertThat(batch.product().id()).isEqualTo(id);
            var stages=batch.steps().stream().map(ProductService.Step::stage).toList();
            var dates=batch.steps().stream().map(s -> LocalDate.parse(s.date())).toList();
            assertThat(stages).containsExactlyElementsOf(TraceFlow.of(p).stages());
            assertThat(dates).isSorted();
            assertThat(dates.stream().distinct().count()).isGreaterThanOrEqualTo(5);
            starts.add(batch.steps().get(0).date());
            ends.add(batch.steps().get(batch.steps().size()-1).date());
            flows.add(stages);
            total+=stages.size();
        }
        assertThat(starts).hasSize(9);
        assertThat(ends).hasSize(9);
        assertThat(flows).hasSize(9);
        assertThat(total).isEqualTo(70);
        assertThat(catalog.trace("HY202608").steps()).filteredOn(s -> s.date().equals("2026-03-24"))
            .extracting(ProductService.Step::stage).containsExactly("采青","摊晾","杀青","揉捻","烘干");
        mvc.perform(get("/trace")).andExpect(status().isOk()).andExpect(content().string(containsString("百花蜜")));
        as("farmer",get("/manage/items/6")).andExpect(status().isOk())
            .andExpect(content().string(containsString("离心取蜜")))
            .andExpect(content().string(org.hamcrest.Matchers.not(containsString("杀青"))));
    }

    @Test void publishingTwoBatchesKeepsCodesAndEventsSeparate() throws Exception {
        var codes=new java.util.HashSet<String>();
        for (String day:List.of("2026-03-20","2026-03-28")) {
            var result=as("garden",post("/manage/new").param("name","春季绿茶")
                .param("picture","tea").param("spec","100 克").param("price","29.00").param("stock","16")
                .param("origin","云南").param("date",day).param("category","山野风味")
                .param("description","一芽一叶").param("firstStage","采青").param("firstRecord","手采鲜叶"))
                .andExpect(status().is3xxRedirection()).andReturn();
            String path=result.getResponse().getRedirectedUrl();
            assertThat(path).startsWith("/manage/items/");
            var p=catalog.get(Long.parseLong(path.substring(path.lastIndexOf('/')+1)));
            assertThat(codes.add(p.getCode())).isTrue();
            var steps=catalog.trace(p.getCode()).steps();
            assertThat(steps).hasSize(1);
            assertThat(steps.get(0).stage()).isEqualTo("采青");
            assertThat(steps.get(0).date()).isEqualTo(day);
            assertThatThrownBy(() -> catalog.addStep(account("garden"),p.getId(),LocalDate.parse(day),"离心取蜜","不适用"))
                .isInstanceOf(BusinessException.class);
            as("garden",post(path+"/events").param("date",day).param("stage","摊晾")
                .param("detail","薄摊鲜叶")).andExpect(redirectedUrl(path));
            assertThat(catalog.get(p.getId()).getCode()).isEqualTo(p.getCode());
            assertThat(catalog.trace(p.getCode()).steps()).extracting(ProductService.Step::stage).containsExactly("采青","摊晾");
        }
        for (var code:codes) assertThat(catalog.trace(code).steps()).hasSize(2);
    }

    @Test void splitAndFulfillOrders() throws Exception {
        MockHttpSession session=new MockHttpSession();
        for (long id:List.of(1L,2L,6L))
            as("buyer",post("/cart/"+id).session(session).param("count","1")).andExpect(redirectedUrl("/cart"));
        as("buyer",get("/cart").session(session)).andExpect(status().isOk());
        var checkout=as("buyer",get("/checkout").session(session)).andExpect(status().isOk()).andReturn();
        var bag=(ShoppingCart.Summary)checkout.getModelAndView().getModel().get("bag");
        assertThat(bag.farms()).isEqualTo(2);
        // 地址校验失败时仍能使用原结算令牌，成功后才拒绝重复提交。
        as("buyer",post("/checkout").session(session).param("token",bag.token())
            .param("recipient",ADDRESS.recipient()).param("phone","invalid").param("address",ADDRESS.address()))
            .andExpect(redirectedUrl("/checkout")).andExpect(flash().attributeExists("warning"));
        for (int attempt=0; attempt<2; attempt++) {
            as("buyer",post("/checkout").session(session).param("token",bag.token())
                .param("recipient",ADDRESS.recipient()).param("phone",ADDRESS.phone()).param("address",ADDRESS.address()))
                .andExpect(redirectedUrl(attempt==0?"/orders":"/cart"));
        }
        as("buyer",get("/orders")).andExpect(status().isOk()).andExpect(content().string(containsString("模拟付款")));
        var orders=trade.own(account("buyer"));
        assertThat(orders).hasSize(2);
        Purchase o=orders.stream().filter(it->it.getSeller().getUsername().equals("farmer")).findFirst().orElseThrow();
        assertThat(o.getLines()).hasSize(2);
        assertThat(o.getTotal()).isEqualByComparingTo("99.70");
        as("field",post("/orders/"+o.getId()+"/pay")).andExpect(status().isForbidden());
        as("buyer",post("/orders/"+o.getId()+"/pay")).andExpect(redirectedUrl("/orders"));
        as("farmer",get("/manage/orders")).andExpect(status().isOk()).andExpect(content().string(containsString("确认发货")));
        String ship="/manage/orders/"+o.getId()+"/ship";
        as("field",post(ship).param("tracking","HY100100")).andExpect(status().isForbidden());
        as("farmer",post(ship).param("tracking","HY100100")).andExpect(redirectedUrl("/manage/orders"));
        as("buyer",post("/orders/"+o.getId()+"/receive")).andExpect(redirectedUrl("/orders"));
        assertThat(trade.sales(account("farmer")).get(0).getState()).isEqualTo(Purchase.State.DONE);
        Purchase other=orders.stream().filter(it->!it.getId().equals(o.getId())).findFirst().orElseThrow();
        trade.customerAction(account("buyer"),other.getId(),"cancel");
        assertThatThrownBy(()->trade.customerAction(account("buyer"),other.getId(),"cancel")).isInstanceOf(BusinessException.class);
        assertThat(catalog.get(1).getStock()).isEqualTo(86);
    }

    @Test void cartAndFavorites() throws Exception {
        as("buyer",post("/favorites/3")).andExpect(redirectedUrl("/products/3"));
        as("buyer",get("/favorites")).andExpect(content().string(containsString("五常稻花香大米")));
        as("buyer",post("/favorites/3")).andExpect(redirectedUrl("/products/3"));
        assertThat(catalog.favorites(account("buyer"))).isEmpty();
        mvc.perform(post("/cart/3").with(csrf()).param("count","999")).andExpect(flash().attributeExists("warning"));
    }

    @Test void hiddenBatchRemainsTraceableButLeavesRecommendations() throws Exception {
        Account farmer = account("farmer");
        var p = catalog.get(2);
        try {
            catalog.changeOffer(farmer, p.getId(), p.getPrice(), p.getStock(), false, p.getVersion());
            mvc.perform(get("/")).andExpect(content().string(
                org.hamcrest.Matchers.not(containsString("赣南脐橙，鲜从枝头来"))));
            mvc.perform(get("/trace?code=HY202602")).andExpect(status().isOk())
                .andExpect(content().string(containsString("赣南纽荷尔脐橙")));
        } finally {
            catalog.changeOffer(farmer, p.getId(), p.getPrice(), p.getStock(), true, catalog.get(p.getId()).getVersion());
        }
    }

    @Test void failedReservationRollsBackEntireOrder() {
        var before=catalog.get(4);
        var rows=List.of(new ShoppingCart.Row(before,2),new ShoppingCart.Row(catalog.get(5),99));
        assertThatThrownBy(()->trade.place(account("admin"),rows,ADDRESS)).isInstanceOf(BusinessException.class);
        assertThat(catalog.get(4).getStock()).isEqualTo(before.getStock());
        assertThat(trade.own(account("admin"))).isEmpty();
    }

    @Test void onlyOneBuyerCanGetLastItem() throws Exception {
        catalog.changeOffer(account("admin"),9,new BigDecimal("20.00"),1,true,catalog.get(9).getVersion());
        var rows=List.of(new ShoppingCart.Row(catalog.get(9),1));
        // 小米属于 grain，使用另一家农户参与抢购，避免触发自购限制。
        Account buyer=account("field");
        var start=new CountDownLatch(1);
        var service=Executors.newFixedThreadPool(2);
        try {
            Callable<Boolean> buy=()->{
                start.await();
                try { trade.place(buyer,rows,ADDRESS); return true; }
                catch (BusinessException soldOut) { return false; }
            };
            var first=service.submit(buy);
            var second=service.submit(buy);
            start.countDown();
            assertThat(Stream.of(first.get(15,TimeUnit.SECONDS),second.get(15,TimeUnit.SECONDS)))
                .containsExactlyInAnyOrder(true,false);
            assertThat(catalog.get(9).getStock()).isZero();
        } finally { service.shutdownNow(); }
    }
}
