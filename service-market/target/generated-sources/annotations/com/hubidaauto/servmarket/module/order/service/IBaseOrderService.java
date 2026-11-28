
@org.welisdoon.web.vertx.annotation.VertxServiceProxy(targetClass = "com.hubidaauto.servmarket.module.order.service.BaseOrderService", address = "{wechat-app-hubida.appID}")
public interface IBaseOrderService{ 

    io.vertx.core.Future<Void>setBaseOrderDao(com.hubidaauto.servmarket.module.order.dao.BaseOrderDao arg0);
    io.vertx.core.Future<Void>initOrderClass();
    io.vertx.core.Future<com.hubidaauto.servmarket.module.order.entity.OrderVO>order(java.lang.String arg0);
    io.vertx.core.Future<Void>start(java.lang.String arg0);
    io.vertx.core.Future<Void>workOrder(java.lang.String arg0);
    io.vertx.core.Future<java.util.List>list(com.hubidaauto.servmarket.module.order.entity.OrderCondition arg0);
    io.vertx.core.Future<com.hubidaauto.servmarket.module.workorder.entity.WorkOrderVO>getWorkOrder(java.lang.String arg0);
    io.vertx.core.Future<java.util.List>getWorkOrders(java.lang.String arg0);
    io.vertx.core.Future<com.hubidaauto.servmarket.module.order.entity.OrderVO>get(java.lang.Long arg0);
    io.vertx.core.Future<java.util.List>getServices(com.hubidaauto.servmarket.module.order.entity.OrderVO arg0);
    io.vertx.core.Future<java.util.List>orderDetail(java.lang.Long arg0);
    io.vertx.core.Future<Void>dismiss(java.lang.Long arg0);
    io.vertx.core.Future<Void>modifyOrder(java.lang.String arg0);
    io.vertx.core.Future<java.util.List>getWorkingUser(java.lang.Long arg0);
}
