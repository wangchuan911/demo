
package com.hubidaauto.servmarket.module.order.service;
public interface BaseOrderService$$ReturnTypeWrapper{ 

    io.vertx.core.Future<Void>setBaseOrderDao(com.hubidaauto.servmarket.module.order.dao.BaseOrderDao arg0);
    io.vertx.core.Future<Void>initOrderClass();
    io.vertx.core.Future<com.hubidaauto.servmarket.module.order.entity.OrderVO>order(java.lang.String arg0);
    io.vertx.core.Future<Void>start(java.lang.String arg0);
    io.vertx.core.Future<Void>workOrder(java.lang.String arg0);
    io.vertx.core.Future<java.util.List<com.hubidaauto.servmarket.module.order.entity.OrderVO>>list(com.hubidaauto.servmarket.module.order.entity.OrderCondition arg0);
    io.vertx.core.Future<com.hubidaauto.servmarket.module.workorder.entity.WorkOrderVO>getWorkOrder(java.lang.String arg0);
    io.vertx.core.Future<java.util.List<com.hubidaauto.servmarket.module.workorder.entity.WorkOrderVO>>getWorkOrders(java.lang.String arg0);
    io.vertx.core.Future<com.hubidaauto.servmarket.module.order.entity.OrderVO>get(java.lang.Long arg0);
    io.vertx.core.Future<java.util.List<com.hubidaauto.servmarket.module.flow.enums.ServiceContent>>getServices(com.hubidaauto.servmarket.module.order.entity.OrderVO arg0);
    io.vertx.core.Future<java.util.List<com.hubidaauto.servmarket.module.order.entity.DetailVO>>orderDetail(java.lang.Long arg0);
    io.vertx.core.Future<Void>dismiss(java.lang.Long arg0);
    io.vertx.core.Future<Void>modifyOrder(java.lang.String arg0);
    io.vertx.core.Future<java.util.List<com.hubidaauto.servmarket.module.user.entity.AppUserVO>>getWorkingUser(java.lang.Long arg0);
}
