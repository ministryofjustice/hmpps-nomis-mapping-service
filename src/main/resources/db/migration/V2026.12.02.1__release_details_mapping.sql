create table release_details_mapping
(
    nomis_booking_id bigint                   not null primary key,
    dps_id           uuid                     not null,
    when_created     timestamp with time zone not null default now(),
    when_updated     timestamp with time zone,
    label            varchar(20),
    mapping_type     varchar(20)              not null,
    constraint release_details_mapping_dps_id_unique unique (dps_id)
);
create index release_details_mapping_when_created_index on release_details_mapping (when_created);
create index release_details_mapping_label_index on release_details_mapping (label);
