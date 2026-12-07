create table legal_status_mapping
(
    dps_id                uuid                     not null primary key,
    nomis_booking_id      bigint                   not null,
    nomis_sequence_number integer                  not null,
    label                 varchar(20),
    mapping_type          varchar(20)              not null,
    when_created          timestamp with time zone not null default now(),
    constraint legal_status_mapping_nomis_id_unique unique (nomis_booking_id, nomis_sequence_number)
);

create index legal_status_mapping_label_index on legal_status_mapping (label);
create index legal_status_mapping_when_created_index on legal_status_mapping (when_created);
