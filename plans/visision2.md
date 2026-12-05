```kotlin
select {
    addColumn {
        column {
            tableSelector("users")
            columnSelector("id")
        }
        alias("user_id")
        execute(DataType.LONG)
    }
}
```
```kotlin
select {
    users.id `as` "user_id" `type` DataType.LONG
}

select {
    column("uu", "id") `as` "user_id" `type` DataType.LONG
}

```
```java
select()
    .add(
        column("users", "id")
            .as("user_id")
            .type(DataType.LONG)
    );
```